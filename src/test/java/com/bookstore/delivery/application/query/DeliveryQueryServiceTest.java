package com.bookstore.delivery.application.query;

import com.bookstore.delivery.domain.DeliveryStatus;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeliveryQueryServiceTest {
    final UUID shipper = UUID.randomUUID();
    final UUID deliveryId = UUID.randomUUID();

    /** Bản giả ghi lại tham số và trả chi tiết có trạng thái tùy chọn. */
    final class StubQueries implements DeliveryQueries {
        String lastStatus = "unset";
        UUID lastShipper;
        String detailStatus = "AWAITING_PICKUP";

        @Override
        public Page<DeliverySummaryView> findForShipper(UUID shipperId, String status, Pageable pageable) {
            lastShipper = shipperId;
            lastStatus = status;
            return new PageImpl<>(List.of(), pageable, 0);
        }

        @Override
        public Optional<DeliveryDetailView> findDetailForShipper(UUID id, UUID shipperId) {
            if (!id.equals(deliveryId) || !shipperId.equals(shipper)) {
                return Optional.empty();
            }
            return Optional.of(new DeliveryDetailView(id, UUID.randomUUID(), "DH1", detailStatus, "A", "09", "HN",
                    100, null, Instant.EPOCH, null, null, null, List.of()));
        }
    }

    final StubQueries stub = new StubQueries();
    final DeliveryQueryService service = new DeliveryQueryService(stub);

    @Test
    void actions_follow_the_status_table() {
        assertThat(DeliveryQueryService.actionsFor(DeliveryStatus.AWAITING_PICKUP)).containsExactly("PICK_UP");
        assertThat(DeliveryQueryService.actionsFor(DeliveryStatus.IN_TRANSIT)).containsExactly("DELIVER", "RETURN");
        for (var s : List.of(DeliveryStatus.DELIVERED, DeliveryStatus.RETURNED, DeliveryStatus.FAILED,
                DeliveryStatus.CANCELLED)) {
            assertThat(DeliveryQueryService.actionsFor(s)).as(s.name()).isEmpty();
        }
    }

    @Test
    void detail_fills_actions_for_owner() {
        stub.detailStatus = "IN_TRANSIT";
        assertThat(service.myDelivery(shipper, deliveryId).actions()).containsExactly("DELIVER", "RETURN");
    }

    @Test
    void detail_of_other_shipper_is_not_found() {
        assertThatThrownBy(() -> service.myDelivery(UUID.randomUUID(), deliveryId))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("DELIVERY_NOT_FOUND");
    }

    @Test
    void list_passes_shipper_and_status_blank_means_all() {
        service.myDeliveries(shipper, "IN_TRANSIT", PageRequest.of(0, 20));
        assertThat(stub.lastShipper).isEqualTo(shipper);
        assertThat(stub.lastStatus).isEqualTo("IN_TRANSIT");

        service.myDeliveries(shipper, " ", PageRequest.of(0, 20));
        assertThat(stub.lastStatus).isNull();
        service.myDeliveries(shipper, null, PageRequest.of(0, 20));
        assertThat(stub.lastStatus).isNull();
    }

    @Test
    void unknown_status_is_rejected() {
        assertThatThrownBy(() -> service.myDeliveries(shipper, "LOST", PageRequest.of(0, 20)))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("DELIVERY_STATUS_INVALID");
    }
}
