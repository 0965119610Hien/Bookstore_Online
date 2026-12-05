package com.bookstore.codsupport;

import com.bookstore.testsupport.IntegrationTestBase;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Nền cho test tích hợp của delivery, payment, dashboard: tạo người dùng và đặt đơn COD qua API thật.
 * <p>
 * Không còn cổng giả: mỗi đơn dùng một sách thật mới tạo (catalog) có 5 cuốn trong kho (inventory), nên các test
 * không giành tồn kho của nhau. Đơn có 1 cuốn, tổng tiền đọc từ giỏ.
 */
public abstract class CodIntegrationTestBase extends IntegrationTestBase {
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

        var bookId = createBookInStock("Số đỏ", 72_000, 5).toString();
        postJson("/api/cart/items", customer.token(), Map.of("bookId", bookId, "quantity", 1)).andExpect(status().isOk());
        var cart = bodyOf(getJson("/api/cart", customer.token()).andExpect(status().isOk()));
        var placed = bodyOf(postJson("/api/orders", customer.token(),
                Map.of("addressId", addressId, "expectedTotal", cart.get("total").asLong()))
                .andExpect(status().isCreated()));
        return new PlacedOrder(UUID.fromString(placed.get("id").asText()), placed.get("orderNo").asText(), bookId,
                cart.get("subtotal").asLong(), placed.get("total").asLong(), customer.token());
    }
}
