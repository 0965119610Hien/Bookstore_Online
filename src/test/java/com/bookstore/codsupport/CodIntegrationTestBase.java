package com.bookstore.codsupport;

import com.bookstore.testsupport.IntegrationTestBase;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Nền cho test tích hợp của delivery, payment, dashboard: tạo người dùng và đặt đơn COD qua API thật.
 * <p>
 * Kho giả của ordering ({@code FakeStockAdapter}, profile fake-ports) chỉ có 20 cuốn mỗi sách, giữ trong bộ nhớ và
 * dùng chung cho mọi test cùng lần chạy. Vì vậy mỗi đơn chỉ đặt <b>1 cuốn</b>, và chỉ dùng sách mà test của ordering
 * không dùng (Dế Mèn, Tắt đèn), để hai bên không giành tồn kho. Tổng tiền đọc từ giỏ, không cố định.
 */
public abstract class CodIntegrationTestBase extends IntegrationTestBase {
    public static final List<String> BOOKS = List.of(
            "00000000-0000-0000-0000-00000000b003",   // Số đỏ, 72.000đ
            "00000000-0000-0000-0000-00000000b005");  // Đắc nhân tâm, 120.000đ
    public static final Duration WAIT = Duration.ofSeconds(15);
    public static final String ADDRESS = "12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng";

    public record User(UUID id, String token) {}

    /** Đơn vừa đặt (PENDING): 1 cuốn {@code bookId}; {@code total} = {@code subtotal} + phí giao. */
    public record PlacedOrder(UUID id, String orderNo, String bookId, long subtotal, long total, String customerToken) {}

    protected User newUser(String role) throws Exception {
        var email = uniqueEmail(role.toLowerCase());
        var id = createAccount(email, role);
        return new User(id, login(email, PASSWORD).get("accessToken").asText());
    }

    /** Khách mới (đợi profile tạo hồ sơ, thêm địa chỉ mặc định) đặt 1 cuốn sách còn hàng. */
    protected PlacedOrder placeOrder() throws Exception {
        var customer = newUser("CUSTOMER");
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> getJson("/api/profile", customer.token()).andExpect(status().isOk()));
        var addressId = bodyOf(postJson("/api/profile/addresses", customer.token(), Map.of(
                "receiverName", "Nguyễn Văn A", "receiverPhone", "0905123456", "province", "Đà Nẵng",
                "district", "Hải Châu", "ward", "Hải Châu 1", "street", "12 Lê Duẩn", "isDefault", true))
                .andExpect(status().isCreated())).get("id").asText();

        String bookId = null;
        for (var candidate : BOOKS) {
            var added = postJson("/api/cart/items", customer.token(), Map.of("bookId", candidate, "quantity", 1))
                    .andReturn().getResponse().getStatus();
            if (added == 200) {
                bookId = candidate;
                break;
            }
        }
        if (bookId == null) {
            throw new IllegalStateException("Kho giả (FakeStockAdapter) đã hết sách dành cho test COD");
        }
        var cart = bodyOf(getJson("/api/cart", customer.token()).andExpect(status().isOk()));
        var placed = bodyOf(postJson("/api/orders", customer.token(),
                Map.of("addressId", addressId, "expectedTotal", cart.get("total").asLong()))
                .andExpect(status().isCreated()));
        return new PlacedOrder(UUID.fromString(placed.get("id").asText()), placed.get("orderNo").asText(), bookId,
                cart.get("subtotal").asLong(), placed.get("total").asLong(), customer.token());
    }
}
