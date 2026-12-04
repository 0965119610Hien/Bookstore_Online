package com.bookstore.ordering.web;

import com.bookstore.ordering.application.CartService;
import com.bookstore.ordering.application.AddressView;
import com.bookstore.ordering.application.CartView;
import com.bookstore.ordering.application.CheckoutPreview;
import com.bookstore.ordering.application.CheckoutFacade;
import com.bookstore.ordering.application.CheckoutIssueView;
import com.bookstore.ordering.application.CheckoutRejectedException;
import com.bookstore.ordering.application.CustomerOrderService;
import com.bookstore.ordering.application.OrderPriceChangedException;
import com.bookstore.ordering.application.OrderProcessingService;
import com.bookstore.ordering.application.PlacedOrder;
import com.bookstore.ordering.application.query.OrderQueryService;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {CartController.class, CustomerOrderController.class, StaffOrderController.class})
@Import(TestSecurityConfig.class)
class OrderingControllersTest {
    static final String CUSTOMER_ID = "11111111-1111-1111-1111-111111111111";
    static final String STAFF_ID = "22222222-2222-2222-2222-222222222222";

    @Autowired MockMvc mvc;
    @MockitoBean CartService carts;
    @MockitoBean CheckoutFacade checkout;
    @MockitoBean CustomerOrderService customerOrders;
    @MockitoBean OrderProcessingService processing;
    @MockitoBean OrderQueryService queries;

    static CartView emptyCart() {
        return new CartView(List.of(), 0, 0, 0, 0, 300_000L, 10, List.of());
    }

    @Test
    void anonymous_gets_401() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void customer_reads_own_cart_by_principal_id() throws Exception {
        when(carts.getCart(UUID.fromString(CUSTOMER_ID))).thenReturn(emptyCart());
        mvc.perform(get("/api/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.freeShippingThreshold").value(300000));
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void checkout_preview_json_matches_fe_types() throws Exception {
        var line = new CartView.Line(UUID.randomUUID(), "Tắt đèn", "tat-den", null, 60_000, 1, 60_000, true, 5);
        var cart = new CartView(List.of(line), 1, 60_000, 30_000, 90_000, 300_000L, 10, List.of());
        var address = new AddressView(UUID.randomUUID(), "A", "0905", "12 Lê Duẩn", true);
        when(checkout.preview(UUID.fromString(CUSTOMER_ID))).thenReturn(new CheckoutPreview(cart, List.of(address), "CASH"));
        mvc.perform(get("/api/checkout/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addresses[0].isDefault").value(true))
                .andExpect(jsonPath("$.cart.lines[0].active").value(true))
                .andExpect(jsonPath("$.cart.lines[0].availableQuantity").value(5))
                .andExpect(jsonPath("$.paymentMethod").value("CASH"));
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void customer_cannot_use_staff_api() throws Exception {
        mvc.perform(get("/api/staff/orders")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = STAFF_ID, roles = "SALES_STAFF")
    void staff_cannot_use_cart() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void validation_errors_are_mapped_per_field() throws Exception {
        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":\"" + UUID.randomUUID() + "\",\"quantity\":11}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.quantity").value("Mỗi đầu sách tối đa 10 cuốn"));
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void place_order_returns_201() throws Exception {
        var id = UUID.randomUUID();
        when(checkout.placeOrder(any())).thenReturn(new PlacedOrder(id, "DH261204000001", 130_000));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":\"" + UUID.randomUUID() + "\",\"expectedTotal\":130000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNo").value("DH261204000001"));
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void checkout_problems_are_422_with_issues_and_price_change_is_409() throws Exception {
        var body = "{\"addressId\":\"" + UUID.randomUUID() + "\",\"expectedTotal\":1}";
        when(checkout.placeOrder(any())).thenThrow(new CheckoutRejectedException(List.of(
                new CheckoutIssueView(UUID.randomUUID(), "Tắt đèn", "OUT_OF_STOCK", "Chỉ còn 1 cuốn", 1))));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CHECKOUT_REJECTED"))
                .andExpect(jsonPath("$.issues[0].title").value("Tắt đèn"));

        doThrow(new OrderPriceChangedException(140_000)).when(checkout).placeOrder(any());
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.newTotal").value(140000));
    }

    @Test
    @WithMockUser(username = CUSTOMER_ID, roles = "CUSTOMER")
    void not_found_is_404_and_reason_is_required() throws Exception {
        var orderId = UUID.randomUUID();
        when(queries.myOrder(any(), eq(orderId))).thenThrow(new DomainException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng"));
        mvc.perform(get("/api/orders/" + orderId)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Không tìm thấy đơn hàng"));

        mvc.perform(post("/api/orders/" + orderId + "/cancel").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    @WithMockUser(username = STAFF_ID, roles = "SALES_STAFF")
    void staff_list_and_confirm_pass_actor_role() throws Exception {
        when(queries.staffOrders(eq("PENDING"), isNull(), any())).thenReturn(new PageImpl<>(List.of()));
        mvc.perform(get("/api/staff/orders").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(0));

        var orderId = UUID.randomUUID();
        var shipper = UUID.randomUUID();
        mvc.perform(post("/api/staff/orders/" + orderId + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipperId\":\"" + shipper + "\"}"))
                .andExpect(status().isOk());
        verify(processing).confirm(orderId, UUID.fromString(STAFF_ID), "SALES_STAFF", shipper);
    }

    @Test
    @WithMockUser(username = STAFF_ID, roles = "ADMIN")
    void invalid_transition_is_422() throws Exception {
        var orderId = UUID.randomUUID();
        doThrow(new DomainException("ORDER_INVALID_TRANSITION", "Không thể chuyển đơn từ DELIVERED sang FAILED"))
                .when(processing).markFailed(eq(orderId), any(), eq("ADMIN"), any());
        mvc.perform(post("/api/staff/orders/" + orderId + "/fail").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Không liên lạc được\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ORDER_INVALID_TRANSITION"));
    }

}
