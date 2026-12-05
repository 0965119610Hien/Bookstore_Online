package com.bookstore.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.ReservationLine;
import com.bookstore.testsupport.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

class InventoryIntegrationTest extends IntegrationTestBase {
    @Autowired OrderStockService orderStock;
    @Autowired TransactionTemplate transactions;

    @Test
    void staff_manages_stock_and_reads_the_ledger() throws Exception {
        String staff = accessTokenFor("SALES_STAFF");
        UUID book = createBook(staff);
        String path = "/api/staff/inventory/" + book;
        getJson(path, null).andExpect(status().isUnauthorized());
        getJson(path, accessTokenFor("CUSTOMER")).andExpect(status().isForbidden());
        getJson(path, staff).andExpect(status().isOk()).andExpect(jsonPath("$.available").value(0));

        postJson(path + "/movements", staff, Map.of("type", "IMPORT", "quantity", 5, "note", "Nhập thử"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.onHand").value(5));
        postJson(path + "/movements", staff, Map.of("type", "MANUAL_OUT", "quantity", 2))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.available").value(3));
        postJson(path + "/movements", staff, Map.of("type", "ADJUST_IN", "quantity", 2))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.available").value(5));
        postJson(path + "/movements", staff, Map.of("type", "ADJUST_OUT", "quantity", 1))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.onHand").value(4));
        postJson(path + "/movements", staff, Map.of("type", "MANUAL_OUT", "quantity", 5))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("OUT_OF_STOCK"));
        postJson(path + "/movements", staff, Map.of("type", "SALE_OUT", "quantity", 1))
                .andExpect(status().isUnprocessableEntity());
        getJson(path + "/movements?size=2&page=1", staff).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.content[1].note").value("Nhập thử"))
                .andExpect(jsonPath("$.content[1].createdBy").isNotEmpty());
    }

    @Test
    void public_catalog_filters_sellable_stock_before_pagination() throws Exception {
        var staff = accessTokenFor("SALES_STAFF");
        var prefix = UUID.randomUUID().toString().substring(0, 8);
        var sellable = createBook(staff, prefix + "-sell");
        var held = createBook(staff, prefix + "-held");
        createBook(staff, prefix + "-empty");
        var hidden = createBook(staff, prefix + "-hidden");
        importStock(staff, sellable, 5);
        importStock(staff, held, 3);
        importStock(staff, hidden, 1);
        putJson("/api/staff/books/" + hidden + "/visibility", staff, Map.of("visible", false))
                .andExpect(status().isOk());
        var order = createOrder(createAccount(uniqueEmail("buyer"), "CUSTOMER"));
        transactions.executeWithoutResult(tx -> orderStock.reserve(order, List.of(
                new ReservationLine(sellable, 2), new ReservationLine(held, 3))));

        var search = "/api/books?q=" + prefix;
        getJson(search + "&size=1", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].availableQuantity").value(0));
        getJson(search + "&size=1&inStock=true", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.page.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].id").value(sellable.toString()))
                .andExpect(jsonPath("$.content[0].availableQuantity").value(3));
        getJson(search + "&size=1&page=1&inStock=true", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content").isEmpty());
        getJson("/api/books/" + prefix + "-held", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(0));
        getJson("/api/books/" + prefix + "-sell", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(3));
        getJson("/api/books/" + prefix + "-hidden", null).andExpect(status().isNotFound());
        getJson("/api/books/" + prefix + "-empty", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(0));
    }

    @Test
    void only_one_transaction_can_take_the_last_copy() throws Exception {
        String staff = accessTokenFor("ADMIN");
        UUID book = createBook(staff);
        importStock(staff, book, 1);
        var buyer = createAccount(uniqueEmail("buyer"), "CUSTOMER");
        var first = createOrder(buyer);
        var second = createOrder(buyer);
        var barrier = new CyclicBarrier(2);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(reserveAtBarrier(first, book, barrier));
            var b = workers.submit(reserveAtBarrier(second, book, barrier));
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(orderStock.availableQuantities(List.of(book, UUID.randomUUID())).values()).containsOnly(0);
        assertThat(jdbc.queryForObject("SELECT reserved FROM inventory.stock_items WHERE book_id = ?", Integer.class, book))
                .isEqualTo(1);
    }

    @Test
    void a_short_line_rolls_back_all_reservations_and_manual_export_preserves_holds() throws Exception {
        String staff = accessTokenFor("ADMIN");
        var books = List.of(createBook(staff), createBook(staff)).stream().sorted().toList();
        var available = books.getFirst();
        var missing = books.getLast();
        importStock(staff, available, 2);
        var order = createOrder(createAccount(uniqueEmail("buyer"), "CUSTOMER"));

        assertThatThrownBy(() -> orderStock.reserve(order, List.of(new ReservationLine(available, 1))))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> transactions.executeWithoutResult(tx -> orderStock.reserve(order,
                List.of(new ReservationLine(available, 2), new ReservationLine(missing, 1)))))
                .isInstanceOf(OutOfStockException.class);
        assertThat(orderStock.availableQuantities(books)).containsEntry(available, 2).containsEntry(missing, 0);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory.stock_reservations WHERE order_id = ?", Long.class, order))
                .isZero();

        transactions.executeWithoutResult(tx -> orderStock.reserve(order, List.of(new ReservationLine(available, 2))));
        postJson("/api/staff/inventory/" + available + "/movements", staff, Map.of("type", "MANUAL_OUT", "quantity", 1))
                .andExpect(status().isUnprocessableEntity());
        transactions.executeWithoutResult(tx -> orderStock.release(order));
        transactions.executeWithoutResult(tx -> orderStock.release(order));
        assertThat(orderStock.availableQuantities(List.of(available))).containsEntry(available, 2);
    }

    @Test
    void commits_and_restocks_exactly_once_with_the_ledger_in_the_same_transaction() throws Exception {
        String staff = accessTokenFor("ADMIN");
        UUID book = createBook(staff);
        importStock(staff, book, 3);
        UUID order = createOrder(createAccount(uniqueEmail("buyer"), "CUSTOMER"));
        transactions.executeWithoutResult(tx -> {
            orderStock.reserve(order, List.of(new ReservationLine(book, 2)));
            orderStock.commit(order);
            orderStock.commit(order);
        });
        assertThat(orderStock.availableQuantities(List.of(book))).containsEntry(book, 1);

        transactions.executeWithoutResult(tx -> {
            orderStock.restock(order);
            tx.setRollbackOnly();
        });
        assertThat(orderStock.availableQuantities(List.of(book))).containsEntry(book, 1);

        try (var workers = Executors.newFixedThreadPool(2)) {
            var barrier = new CyclicBarrier(2);
            Callable<Void> restock = () -> {
                barrier.await(8, TimeUnit.SECONDS);
                transactions.executeWithoutResult(tx -> orderStock.restock(order));
                return null;
            };
            var first = workers.submit(restock);
            var second = workers.submit(restock);
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }
        assertThat(orderStock.availableQuantities(List.of(book))).containsEntry(book, 3);
        assertThat(jdbc.queryForList("""
                SELECT type FROM inventory.stock_movements WHERE book_id = ? AND reference_id = ? ORDER BY type
                """, String.class, book, order.toString())).containsExactly("RETURN_IN", "SALE_OUT");
    }

    private Callable<Boolean> reserveAtBarrier(UUID order, UUID book, CyclicBarrier barrier) {
        return () -> {
            barrier.await(8, TimeUnit.SECONDS);
            try {
                transactions.executeWithoutResult(tx -> orderStock.reserve(order, List.of(new ReservationLine(book, 1))));
                return true;
            } catch (OutOfStockException ex) {
                assertThat(ex.available()).isZero();
                return false;
            }
        };
    }

    private UUID createBook(String staff) throws Exception {
        return createBook(staff, UUID.randomUUID().toString().substring(0, 12));
    }

    private UUID createBook(String staff, String slug) throws Exception {
        var data = bodyOf(postJson("/api/staff/books", staff, Map.of("isbn", slug, "slug", slug,
                "title", "Sách kiểm thử kho", "price", 100)).andExpect(status().isCreated()));
        return UUID.fromString(data.path("id").asText());
    }

    private void importStock(String staff, UUID book, int quantity) throws Exception {
        postJson("/api/staff/inventory/" + book + "/movements", staff, Map.of("type", "IMPORT", "quantity", quantity))
                .andExpect(status().isCreated());
    }

    private UUID createOrder(UUID customer) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ordering.orders (id, order_no, customer_id, status, receiver_name, receiver_phone,
                    shipping_address, subtotal, total, placed_at)
                VALUES (?, ?, ?, 'PENDING', 'Test', '0123456789', 'Test', 100, 100, now())
                """, id, id.toString().substring(0, 18), customer);
        return id;
    }
}
