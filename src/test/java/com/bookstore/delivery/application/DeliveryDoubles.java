package com.bookstore.delivery.application;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;
import com.bookstore.delivery.domain.DeliveryRepository;
import com.bookstore.ordering.OrderFulfillmentPort;
import com.bookstore.shared.domain.DomainException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Bản giả trong bộ nhớ cho test application của delivery, không cần Spring hay DB. */
final class DeliveryDoubles {
    private DeliveryDoubles() {
    }

    /** Lưu bản sao (giống DB): sửa đối tượng đã đọc mà không save thì kho không đổi. */
    static final class Deliveries implements DeliveryRepository {
        final Map<UUID, Delivery> byId = new LinkedHashMap<>();
        int saves;

        @Override
        public DeliveryId nextId() {
            return DeliveryId.newId();
        }

        @Override
        public Optional<Delivery> findById(DeliveryId id) {
            return Optional.ofNullable(byId.get(id.value())).map(Deliveries::copy);
        }

        @Override
        public Optional<Delivery> findByOrderId(UUID orderId) {
            return byId.values().stream().filter(d -> d.orderId().equals(orderId)).findFirst().map(Deliveries::copy);
        }

        @Override
        public void save(Delivery delivery) {
            saves++;
            var version = delivery.version() == null ? 0 : delivery.version() + 1;
            byId.put(delivery.id().value(), Delivery.restore(delivery.id(), delivery.orderId(), delivery.orderNo(),
                    delivery.shipperId(), delivery.status(), delivery.receiverName(), delivery.receiverPhone(),
                    delivery.address(), delivery.codAmount(), delivery.reason(), delivery.assignedAt(),
                    delivery.pickedUpAt(), delivery.deliveredAt(), delivery.closedAt(), version));
        }

        Delivery get(UUID id) {
            return byId.get(id);
        }

        private static Delivery copy(Delivery d) {
            return Delivery.restore(d.id(), d.orderId(), d.orderNo(), d.shipperId(), d.status(), d.receiverName(),
                    d.receiverPhone(), d.address(), d.codAmount(), d.reason(), d.assignedAt(), d.pickedUpAt(),
                    d.deliveredAt(), d.closedAt(), d.version());
        }
    }

    /** Ghi lại lời gọi; đặt {@link #failWith} để giả lập ordering từ chối (đơn đã bị hủy, sai shipper...). */
    static final class Fulfillment implements OrderFulfillmentPort {
        record Call(String action, UUID orderId, UUID shipperId, String reason) {}

        final List<Call> calls = new ArrayList<>();
        DomainException failWith;

        @Override
        public void markShipping(UUID orderId, UUID shipperId) {
            record("SHIPPING", orderId, shipperId, null);
        }

        @Override
        public void markDelivered(UUID orderId, UUID shipperId) {
            record("DELIVERED", orderId, shipperId, null);
        }

        @Override
        public void markReturned(UUID orderId, UUID shipperId, String reason) {
            record("RETURNED", orderId, shipperId, reason);
        }

        private void record(String action, UUID orderId, UUID shipperId, String reason) {
            calls.add(new Call(action, orderId, shipperId, reason));
            if (failWith != null) {
                throw failWith;
            }
        }
    }
}
