package com.bookstore.delivery.web;

import com.bookstore.delivery.application.ShipperDeliveryService;
import com.bookstore.delivery.application.query.DeliveryDetailView;
import com.bookstore.delivery.application.query.DeliveryQueryService;
import com.bookstore.delivery.application.query.DeliverySummaryView;
import com.bookstore.delivery.web.dto.ReturnDeliveryRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Chuyến giao của shipper đang đăng nhập. Id shipper luôn lấy từ token, không nhận từ client.
 * Mỗi thao tác trả về chi tiết chuyến giao sau khi đổi.
 */
@RestController
@PreAuthorize("hasRole('SHIPPER')")
class ShipperDeliveryController {
    private final ShipperDeliveryService deliveries;
    private final DeliveryQueryService queries;

    ShipperDeliveryController(ShipperDeliveryService deliveries, DeliveryQueryService queries) {
        this.deliveries = deliveries;
        this.queries = queries;
    }

    /** @param status lọc theo trạng thái chuyến giao (AWAITING_PICKUP, IN_TRANSIT...); bỏ trống = tất cả */
    @GetMapping("/api/shipper/deliveries")
    PagedModel<DeliverySummaryView> list(@RequestParam(required = false) String status,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(queries.myDeliveries(CurrentUser.get().id(), status,
                DeliveryPages.newestFirst(page, size)));
    }

    @GetMapping("/api/shipper/deliveries/{deliveryId}")
    DeliveryDetailView detail(@PathVariable UUID deliveryId) {
        return queries.myDelivery(CurrentUser.get().id(), deliveryId);
    }

    @PostMapping("/api/shipper/deliveries/{deliveryId}/pick-up")
    DeliveryDetailView pickUp(@PathVariable UUID deliveryId) {
        var shipperId = CurrentUser.get().id();
        deliveries.pickUp(deliveryId, shipperId);
        return queries.myDelivery(shipperId, deliveryId);
    }

    @PostMapping("/api/shipper/deliveries/{deliveryId}/deliver")
    DeliveryDetailView deliver(@PathVariable UUID deliveryId) {
        var shipperId = CurrentUser.get().id();
        deliveries.complete(deliveryId, shipperId);
        return queries.myDelivery(shipperId, deliveryId);
    }

    @PostMapping("/api/shipper/deliveries/{deliveryId}/return")
    DeliveryDetailView returnByCustomer(@PathVariable UUID deliveryId,
                                        @Valid @RequestBody ReturnDeliveryRequest request) {
        var shipperId = CurrentUser.get().id();
        deliveries.returnByCustomer(deliveryId, shipperId, request.reason());
        return queries.myDelivery(shipperId, deliveryId);
    }
}
