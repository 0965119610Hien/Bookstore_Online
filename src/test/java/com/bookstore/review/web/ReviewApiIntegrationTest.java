package com.bookstore.review.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.testsupport.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;

class ReviewApiIntegrationTest extends IntegrationTestBase {
    private static final String CUSTOMER = "/api/account/reviews/order-items/";
    private static final String STAFF = "/api/staff/reviews";

    @Autowired
    @Qualifier("reviewRatingBackfill")
    ApplicationRunner ratingBackfill;

    @Test
    void only_delivered_lines_owned_by_customers_accept_one_review() throws Exception {
        var admin = account("ADMIN");
        var buyer = account("CUSTOMER");
        var other = account("CUSTOMER");
        var shipper = account("SHIPPER");
        var bookId = book(admin.token());
        var delivered = CUSTOMER + line(buyer, shipper, bookId, true);
        var pending = CUSTOMER + line(buyer, shipper, bookId, false);
        var input = Map.of("rating", 4, "comment", "Giao sách đúng hẹn");

        getJson(delivered, null).andExpect(status().isUnauthorized());
        getJson(delivered, shipper.token()).andExpect(status().isForbidden());
        getJson(delivered, buyer.token()).andExpect(status().isNoContent());
        getJson(delivered, other.token()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REVIEW_LINE_NOT_ELIGIBLE"));
        postJson(pending, buyer.token(), input).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REVIEW_LINE_NOT_ELIGIBLE"));
        postJson(delivered, other.token(), input).andExpect(status().isUnprocessableEntity());
        postJson(delivered, admin.token(), input).andExpect(status().isForbidden());
        for (int score : List.of(0, 6)) {
            postJson(delivered, buyer.token(), Map.of("rating", score)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.rating").exists());
        }
        postJson(delivered, buyer.token(), Map.of("comment", "Chưa chọn điểm")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.rating").exists());
        postJson(delivered, buyer.token(), Map.of("rating", 4.5)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.rating").exists());

        postJson(delivered, buyer.token(), input).andExpect(status().isCreated());
        postJson(delivered, buyer.token(), input).andExpect(status().isConflict());
        putJson(delivered, other.token(), input).andExpect(status().isNotFound());
        putJson(delivered, buyer.token(), Map.of("rating", 7)).andExpect(status().isBadRequest());
        putJson(delivered, buyer.token(), Map.of("rating", 5, "comment", "  Đã đọc xong  "))
                .andExpect(status().isNoContent());
        getJson(delivered, buyer.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("Đã đọc xong"));

        getJson("/api/reviews?bookId=" + bookId, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rating").value(5))
                .andExpect(jsonPath("$.content[0].userId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.content[0].hiddenReason").doesNotHaveJsonPath());
        getJson("/api/reviews?bookId=" + UUID.randomUUID(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void moderation_tracks_actor_reason_and_visibility_even_after_owner_edit() throws Exception {
        var admin = account("ADMIN");
        var sales = account("SALES_STAFF");
        var buyer = account("CUSTOMER");
        var shipper = account("SHIPPER");
        var bookId = book(admin.token());
        var own = CUSTOMER + line(buyer, shipper, bookId, true);
        var publicly = "/api/reviews?bookId=" + bookId;
        postJson(own, buyer.token(), Map.of("rating", 4, "comment", "Nội dung đánh giá"))
                .andExpect(status().isCreated());
        assertBookRating(bookId, 4.0, 1);
        var id = bodyOf(getJson(own, buyer.token())).path("id").asText();
        var hide = STAFF + "/" + id + "/hide";
        var show = STAFF + "/" + id + "/show";

        getJson(STAFF, null).andExpect(status().isUnauthorized());
        getJson(STAFF, buyer.token()).andExpect(status().isForbidden());
        putJson(hide, shipper.token(), Map.of("reason", "Lý do")).andExpect(status().isForbidden());
        getJson(STAFF + "?status=UNKNOWN", sales.token()).andExpect(status().isUnprocessableEntity());
        putJson(hide, sales.token(), Map.of("reason", "  ")).andExpect(status().isBadRequest());
        putJson(hide, sales.token(), Map.of("reason", "x".repeat(501))).andExpect(status().isBadRequest());
        putJson(hide, sales.token(), Map.of("reason", "Cần xem lại")).andExpect(status().isNoContent());
        assertBookRating(bookId, 0.0, 0);
        putJson(hide, sales.token(), Map.of("reason", "Thử lặp")).andExpect(status().isUnprocessableEntity());
        var visible = bodyOf(getJson(STAFF + "?status=VISIBLE", admin.token()).andExpect(status().isOk()));
        assertThat(visible.path("content")).noneMatch(review -> review.path("id").asText().equals(id));
        var hidden = bodyOf(getJson(STAFF + "?status=HIDDEN", admin.token()).andExpect(status().isOk()));
        assertThat(hidden.path("content")).filteredOn(review -> review.path("id").asText().equals(id))
                .singleElement().satisfies(review -> {
                    assertThat(review.path("hiddenBy").asText()).isEqualTo(sales.id().toString());
                    assertThat(review.path("hiddenReason").asText()).isEqualTo("Cần xem lại");
                    assertThat(review.path("hiddenAt").isTextual()).isTrue();
                });
        getJson(publicly, null).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());

        putJson(own, buyer.token(), Map.of("rating", 3)).andExpect(status().isNoContent());
        assertBookRating(bookId, 0.0, 0);
        getJson(own, buyer.token()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("HIDDEN"));
        getJson(publicly, null).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());

        putJson(show, admin.token(), Map.of()).andExpect(status().isBadRequest());
        putJson(show, admin.token(), Map.of("reason", "Đã kiểm tra lại")).andExpect(status().isNoContent());
        assertBookRating(bookId, 3.0, 1);
        getJson(publicly, null).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].rating").value(3));
        assertThat(jdbc.queryForObject("""
                select status = 'VISIBLE' and hidden_by is null and hidden_reason is null and hidden_at is null
                from review.reviews where id = ?
                """, Boolean.class, UUID.fromString(id))).isTrue();
        assertThat(jdbc.queryForList("""
                select action, actor_id, payload ->> 'reason' as reason
                from shared.audit_logs where entity = 'Review' and entity_id = ?
                """, id)).containsExactlyInAnyOrder(
                Map.of("action", "REVIEW_HIDDEN", "actor_id", sales.id(), "reason", "Cần xem lại"),
                Map.of("action", "REVIEW_SHOWN", "actor_id", admin.id(), "reason", "Đã kiểm tra lại"));
    }

    @Test
    void concurrent_reviews_update_the_same_book_total_and_published_edits_update_the_average() throws Exception {
        var admin = account("ADMIN");
        var firstBuyer = account("CUSTOMER");
        var secondBuyer = account("CUSTOMER");
        var shipper = account("SHIPPER");
        var bookId = book(admin.token());
        var firstLine = CUSTOMER + line(firstBuyer, shipper, bookId, true);
        var secondLine = CUSTOMER + line(secondBuyer, shipper, bookId, true);
        var barrier = new CyclicBarrier(2);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                barrier.await(8, TimeUnit.SECONDS);
                return postJson(firstLine, firstBuyer.token(), Map.of("rating", 5)).andReturn().getResponse().getStatus();
            });
            var second = workers.submit(() -> {
                barrier.await(8, TimeUnit.SECONDS);
                return postJson(secondLine, secondBuyer.token(), Map.of("rating", 2)).andReturn().getResponse().getStatus();
            });
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactly(201, 201);
        }
        assertBookRating(bookId, 3.5, 2);
        putJson(secondLine, secondBuyer.token(), Map.of("rating", 4)).andExpect(status().isNoContent());
        assertBookRating(bookId, 4.5, 2);
    }

    @Test
    void backfill_counts_only_public_reviews_and_leaves_correct_rows_unchanged() throws Exception {
        var admin = account("ADMIN");
        var buyer = account("CUSTOMER");
        var shipper = account("SHIPPER");
        var bookId = book(admin.token());
        var visibleLine = line(buyer, shipper, bookId, true);
        var hiddenLine = line(buyer, shipper, bookId, true);
        jdbc.update("""
                insert into review.reviews (id, book_id, user_id, order_item_id, rating, created_at, updated_at)
                values (?, ?, ?, ?, 5, now(), now())
                """, UUID.randomUUID(), bookId, buyer.id(), visibleLine);
        jdbc.update("""
                insert into review.reviews (id, book_id, user_id, order_item_id, rating, status,
                    hidden_by, hidden_reason, hidden_at, created_at, updated_at)
                values (?, ?, ?, ?, 1, 'HIDDEN', ?, 'Kiểm thử', now(), now(), now())
                """, UUID.randomUUID(), bookId, buyer.id(), hiddenLine, admin.id());
        assertBookRating(bookId, 0.0, 0);
        ratingBackfill.run(new DefaultApplicationArguments());
        assertBookRating(bookId, 5.0, 1);

        var version = jdbc.queryForObject("select version from catalog.books where id = ?", Integer.class, bookId);
        ratingBackfill.run(new DefaultApplicationArguments());
        assertThat(jdbc.queryForObject("select version from catalog.books where id = ?", Integer.class, bookId))
                .isEqualTo(version);
    }

    @Test
    void database_rejects_a_second_concurrent_review_for_the_same_line() throws Exception {
        var buyer = account("CUSTOMER");
        var shipper = account("SHIPPER");
        var bookId = book(account("ADMIN").token());
        var lineId = line(buyer, shipper, bookId, true);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var endpoint = CUSTOMER + lineId;
            var first = workers.submit(() -> postJson(endpoint, buyer.token(), Map.of("rating", 3))
                    .andReturn().getResponse().getStatus());
            var second = workers.submit(() -> postJson(endpoint, buyer.token(), Map.of("rating", 5))
                    .andReturn().getResponse().getStatus());
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from review.reviews where order_item_id = ?",
                Long.class, lineId)).isEqualTo(1L);
    }

    private Account account(String role) throws Exception {
        var email = uniqueEmail(role.toLowerCase());
        var id = createAccount(email, role);
        return new Account(id, login(email, PASSWORD).path("accessToken").asText());
    }

    private void assertBookRating(UUID bookId, double average, int count) throws Exception {
        var slug = jdbc.queryForObject("select slug from catalog.books where id = ?", String.class, bookId);
        getJson("/api/books/" + slug, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.ratingAvg").value(average))
                .andExpect(jsonPath("$.ratingCount").value(count));
    }

    private UUID book(String adminToken) throws Exception {
        var slug = UUID.randomUUID().toString().substring(0, 12);
        var request = Map.of("isbn", slug, "slug", slug, "title", "Sách kiểm thử đánh giá", "price", 70_000);
        return UUID.fromString(bodyOf(postJson("/api/staff/books", adminToken, request)
                .andExpect(status().isCreated())).path("id").asText());
    }

    private UUID line(Account buyer, Account shipper, UUID bookId, boolean delivered) {
        var orderId = UUID.randomUUID();
        var lineId = UUID.randomUUID();
        jdbc.update("""
                insert into ordering.orders (id, order_no, customer_id, status, receiver_name, receiver_phone,
                    shipping_address, subtotal, total, shipper_id, placed_at, delivered_at)
                values (?, ?, ?, ?, 'Người nhận', '0900000000', 'Địa chỉ', 70000, 70000, ?, now(),
                    case when ? then now() end)
                """, orderId, "DH" + orderId.toString().substring(0, 13), buyer.id(),
                delivered ? "DELIVERED" : "PENDING", delivered ? shipper.id() : null, delivered);
        jdbc.update("""
                insert into ordering.order_items (id, order_id, book_id, title_snapshot, unit_price, quantity, line_total)
                values (?, ?, ?, 'Sách kiểm thử đánh giá', 70000, 1, 70000)
                """, lineId, orderId, bookId);
        return lineId;
    }

    private record Account(UUID id, String token) {}
}
