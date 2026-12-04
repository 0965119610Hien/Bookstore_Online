package com.bookstore.payment.web;

import com.bookstore.payment.application.CashRemittanceService;
import com.bookstore.payment.application.RemittanceResult;
import com.bookstore.payment.application.query.CashPaymentView;
import com.bookstore.payment.application.query.PaymentQueryService;
import com.bookstore.payment.application.query.ShipperCashView;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = StaffPaymentController.class)
@Import(TestSecurityConfig.class)
class StaffPaymentControllerTest {
    static final String STAFF_ID = "22222222-2222-2222-2222-222222222222";
    static final UUID STAFF = UUID.fromString(STAFF_ID);
    static final UUID PAYMENT = UUID.fromString("66666666-6666-6666-6666-666666666666");
    static final UUID ORDER = UUID.fromString("55555555-5555-5555-5555-555555555555");
    static final UUID SHIPPER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    @Autowired MockMvc mvc;
    @MockitoBean CashRemittanceService remittance;
    @MockitoBean PaymentQueryService queries;

    static CashPaymentView view(String status) {
        return new CashPaymentView(PAYMENT, ORDER, "DH261204000001", 260_000, "CASH", status, SHIPPER,
                T0.plusSeconds(60), "REMITTED".equals(status) ? STAFF : null,
                "REMITTED".equals(status) ? T0.plusSeconds(120) : null, null, T0);
    }

    // ---------------------------------------------------------------- phân quyền

    @Test
    void anonymous_gets_401() throws Exception {
        mvc.perform(get("/api/staff/payments")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SHIPPER")
    void shipper_gets_403() throws Exception {
        mvc.perform(get("/api/staff/payments")).andExpect(status().isForbidden());
        mvc.perform(post("/api/staff/payments/" + PAYMENT + "/remit")).andExpect(status().isForbidden());
        verifyNoInteractions(remittance, queries);
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "CUSTOMER")
    void customer_gets_403() throws Exception {
        mvc.perform(get("/api/staff/payments/outstanding")).andExpect(status().isForbidden());
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"paymentIds\":[\"" + PAYMENT + "\"]}")).andExpect(status().isForbidden());
        verifyNoInteractions(remittance);
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "ADMIN")
    void admin_is_allowed() throws Exception {
        when(queries.outstandingByShipper()).thenReturn(List.of());
        mvc.perform(get("/api/staff/payments/outstanding")).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- đọc

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void list_passes_filters_caps_page_size_and_returns_paged_json() throws Exception {
        var pageable = ArgumentCaptor.forClass(Pageable.class);
        when(queries.list(eq("COLLECTED"), eq(SHIPPER), eq("2612"), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(view("COLLECTED")), inv.getArgument(3), 1));

        mvc.perform(get("/api/staff/payments").param("status", "COLLECTED").param("shipperId", SHIPPER.toString())
                        .param("q", "2612").param("size", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(PAYMENT.toString()))
                .andExpect(jsonPath("$.content[0].orderId").value(ORDER.toString()))
                .andExpect(jsonPath("$.content[0].orderNo").value("DH261204000001"))
                .andExpect(jsonPath("$.content[0].amount").value(260000))
                .andExpect(jsonPath("$.content[0].method").value("CASH"))
                .andExpect(jsonPath("$.content[0].status").value("COLLECTED"))
                .andExpect(jsonPath("$.content[0].collectedBy").value(SHIPPER.toString()))
                .andExpect(jsonPath("$.content[0].collectedAt").value("2026-12-04T03:01:00Z"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-12-04T03:00:00Z"))
                .andExpect(jsonPath("$.page.size").value(100))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        verify(queries).list(eq("COLLECTED"), eq(SHIPPER), eq("2612"), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt")).isNotNull();
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void outstanding_json() throws Exception {
        when(queries.outstandingByShipper()).thenReturn(List.of(new ShipperCashView(SHIPPER, 3, 780_000)));
        mvc.perform(get("/api/staff/payments/outstanding"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].shipperId").value(SHIPPER.toString()))
                .andExpect(jsonPath("$[0].count").value(3))
                .andExpect(jsonPath("$[0].amount").value(780000));
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void unknown_status_is_422_and_unknown_payment_is_404() throws Exception {
        when(queries.list(eq("PAID"), any(), any(), any()))
                .thenThrow(new DomainException("PAYMENT_STATUS_INVALID", "Trạng thái khoản thu không hợp lệ"));
        mvc.perform(get("/api/staff/payments").param("status", "PAID"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_STATUS_INVALID"));

        when(queries.get(PAYMENT)).thenThrow(new DomainException("PAYMENT_NOT_FOUND", "Không tìm thấy khoản thu"));
        mvc.perform(get("/api/staff/payments/" + PAYMENT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
    }

    // ---------------------------------------------------------------- xác nhận nộp tiền

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void remit_one_uses_principal_and_returns_view() throws Exception {
        when(queries.get(PAYMENT)).thenReturn(view("REMITTED"));
        mvc.perform(post("/api/staff/payments/" + PAYMENT + "/remit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMITTED"))
                .andExpect(jsonPath("$.remittedTo").value(STAFF_ID))
                .andExpect(jsonPath("$.remittedAt").value("2026-12-04T03:02:00Z"));
        verify(remittance).remit(PAYMENT, STAFF);
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "ADMIN")
    void remit_batch_returns_count_and_amount() throws Exception {
        var other = UUID.randomUUID();
        when(remittance.remitBatch(List.of(PAYMENT, other), STAFF)).thenReturn(new RemittanceResult(2, 375_000));
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentIds\":[\"" + PAYMENT + "\",\"" + other + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.amount").value(375000));
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void invalid_batches_are_400_and_service_not_called() throws Exception {
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.paymentIds").value("Chưa chọn khoản thu nào"));
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        var tooMany = String.join(",", java.util.Collections.nCopies(101, "\"" + PAYMENT + "\""));
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentIds\":[" + tooMany + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentIds").value("Mỗi lần xác nhận tối đa 100 khoản"));
        mvc.perform(post("/api/staff/payments/remit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentIds\":[null]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(remittance);
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void remitting_payment_not_collected_is_422() throws Exception {
        when(remittance.remit(PAYMENT, STAFF)).thenThrow(new DomainException("PAYMENT_INVALID_TRANSITION",
                "Khoản thu đang ở trạng thái \"Đã nộp về\", không thể chuyển sang \"Đã nộp về\""));
        mvc.perform(post("/api/staff/payments/" + PAYMENT + "/remit"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_INVALID_TRANSITION"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void concurrent_remit_is_409() throws Exception {
        when(remittance.remit(PAYMENT, STAFF))
                .thenThrow(new ObjectOptimisticLockingFailureException("CashPaymentJpaEntity", PAYMENT));
        mvc.perform(post("/api/staff/payments/" + PAYMENT + "/remit"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    @WithCurrentUser(id = STAFF_ID, role = "SALES_STAFF")
    void bad_payment_id_is_400() throws Exception {
        mvc.perform(post("/api/staff/payments/not-a-uuid/remit")).andExpect(status().isBadRequest());
    }
}
