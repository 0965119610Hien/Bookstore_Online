package com.bookstore.delivery.web;

import com.bookstore.delivery.application.ShipperDeliveryService;
import com.bookstore.delivery.application.query.DeliveryDetailView;
import com.bookstore.delivery.application.query.DeliveryQueryService;
import com.bookstore.delivery.application.query.DeliverySummaryView;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ShipperDeliveryController.class)
@Import(TestSecurityConfig.class)
class ShipperDeliveryControllerTest {
    static final String SHIPPER_ID = "33333333-3333-3333-3333-333333333333";
    static final UUID SHIPPER = UUID.fromString(SHIPPER_ID);
    static final UUID DELIVERY = UUID.fromString("44444444-4444-4444-4444-444444444444");
    static final UUID ORDER = UUID.fromString("55555555-5555-5555-5555-555555555555");
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    @Autowired MockMvc mvc;
    @MockitoBean ShipperDeliveryService deliveries;
    @MockitoBean DeliveryQueryService queries;

    static DeliveryDetailView detail(String status, List<String> actions) {
        return new DeliveryDetailView(DELIVERY, ORDER, "DH261204000001", status, "Nguyễn Văn A", "0905123456",
                "12 Lê Duẩn, Đà Nẵng", 260_000, null, T0, null, null, null, actions);
    }

    // ---------------------------------------------------------------- phân quyền

    @Test
    void anonymous_gets_401() throws Exception {
        mvc.perform(get("/api/shipper/deliveries")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "CUSTOMER")
    void customer_gets_403() throws Exception {
        mvc.perform(get("/api/shipper/deliveries")).andExpect(status().isForbidden());
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/pick-up")).andExpect(status().isForbidden());
        verifyNoInteractions(deliveries);
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SALES_STAFF")
    void sales_staff_gets_403() throws Exception {
        mvc.perform(get("/api/shipper/deliveries/" + DELIVERY)).andExpect(status().isForbidden());
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "ADMIN")
    void admin_gets_403() throws Exception {
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/deliver")).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- đọc

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void list_uses_principal_id_status_filter_and_paging_json() throws Exception {
        var row = new DeliverySummaryView(DELIVERY, ORDER, "DH261204000001", "AWAITING_PICKUP", "Nguyễn Văn A",
                "0905123456", "12 Lê Duẩn, Đà Nẵng", 260_000, T0, null, null);
        var pageable = ArgumentCaptor.forClass(Pageable.class);
        when(queries.myDeliveries(eq(SHIPPER), eq("AWAITING_PICKUP"), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(row), inv.getArgument(2), 1));

        mvc.perform(get("/api/shipper/deliveries").param("status", "AWAITING_PICKUP").param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(DELIVERY.toString()))
                .andExpect(jsonPath("$.content[0].orderNo").value("DH261204000001"))
                .andExpect(jsonPath("$.content[0].status").value("AWAITING_PICKUP"))
                .andExpect(jsonPath("$.content[0].codAmount").value(260000))
                .andExpect(jsonPath("$.content[0].assignedAt").value("2026-12-04T03:00:00Z"))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.size").value(50))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        verify(queries).myDeliveries(eq(SHIPPER), eq("AWAITING_PICKUP"), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50); // giới hạn 50/trang
        assertThat(pageable.getValue().getSort().getOrderFor("assignedAt")).isNotNull();
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void detail_json_has_actions() throws Exception {
        when(queries.myDelivery(SHIPPER, DELIVERY)).thenReturn(detail("IN_TRANSIT", List.of("DELIVER", "RETURN")));
        mvc.perform(get("/api/shipper/deliveries/" + DELIVERY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(ORDER.toString()))
                .andExpect(jsonPath("$.receiverPhone").value("0905123456"))
                .andExpect(jsonPath("$.address").value("12 Lê Duẩn, Đà Nẵng"))
                .andExpect(jsonPath("$.actions[0]").value("DELIVER"))
                .andExpect(jsonPath("$.actions[1]").value("RETURN"));
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void detail_of_someone_else_is_404() throws Exception {
        when(queries.myDelivery(SHIPPER, DELIVERY))
                .thenThrow(new DomainException("DELIVERY_NOT_FOUND", "Không tìm thấy chuyến giao"));
        mvc.perform(get("/api/shipper/deliveries/" + DELIVERY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DELIVERY_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Không tìm thấy chuyến giao"));
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void unknown_status_filter_is_422() throws Exception {
        when(queries.myDeliveries(eq(SHIPPER), eq("LOST"), any()))
                .thenThrow(new DomainException("DELIVERY_STATUS_INVALID", "Trạng thái giao hàng không hợp lệ"));
        mvc.perform(get("/api/shipper/deliveries").param("status", "LOST"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DELIVERY_STATUS_INVALID"));
    }

    // ---------------------------------------------------------------- thao tác

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void pick_up_uses_principal_and_returns_detail() throws Exception {
        when(queries.myDelivery(SHIPPER, DELIVERY)).thenReturn(detail("IN_TRANSIT", List.of("DELIVER", "RETURN")));
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/pick-up"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));
        verify(deliveries).pickUp(DELIVERY, SHIPPER);
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void deliver_uses_principal() throws Exception {
        when(queries.myDelivery(SHIPPER, DELIVERY)).thenReturn(detail("DELIVERED", List.of()));
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/deliver"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.actions.length()").value(0));
        verify(deliveries).complete(DELIVERY, SHIPPER);
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void return_passes_reason() throws Exception {
        when(queries.myDelivery(SHIPPER, DELIVERY)).thenReturn(detail("RETURNED", List.of()));
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/return")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Sách bị rách bìa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"));
        verify(deliveries).returnByCustomer(DELIVERY, SHIPPER, "Sách bị rách bìa");
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void return_without_reason_is_400_and_service_not_called() throws Exception {
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/return")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.reason").value("Vui lòng nhập lý do khách trả hàng"));
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/return")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/return")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").value("Lý do tối đa 500 ký tự"));
        verifyNoInteractions(deliveries);
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void ordering_rejection_is_422_with_detail() throws Exception {
        doThrow(new DomainException("ORDER_INVALID_TRANSITION", "Không thể chuyển đơn từ CANCELLED sang SHIPPING"))
                .when(deliveries).pickUp(DELIVERY, SHIPPER);
        mvc.perform(post("/api/shipper/deliveries/" + DELIVERY + "/pick-up"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ORDER_INVALID_TRANSITION"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @WithCurrentUser(id = SHIPPER_ID, role = "SHIPPER")
    void bad_delivery_id_is_400() throws Exception {
        mvc.perform(get("/api/shipper/deliveries/not-a-uuid")).andExpect(status().isBadRequest());
    }
}
