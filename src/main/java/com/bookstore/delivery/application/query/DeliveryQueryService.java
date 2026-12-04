package com.bookstore.delivery.application.query;

import com.bookstore.delivery.domain.DeliveryStatus;
import com.bookstore.shared.domain.DomainException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Đọc chuyến giao cho shipper đang đăng nhập: chỉ thấy chuyến được giao cho mình. */
@Service
@Transactional(readOnly = true)
public class DeliveryQueryService {
    public static final String PICK_UP = "PICK_UP";
    public static final String DELIVER = "DELIVER";
    public static final String RETURN = "RETURN";

    private final DeliveryQueries queries;

    public DeliveryQueryService(DeliveryQueries queries) {
        this.queries = queries;
    }

    /** @param status null hoặc rỗng = mọi trạng thái */
    public Page<DeliverySummaryView> myDeliveries(UUID shipperId, String status, Pageable pageable) {
        return queries.findForShipper(shipperId, parseStatus(status), pageable);
    }

    public DeliveryDetailView myDelivery(UUID shipperId, UUID deliveryId) {
        var view = queries.findDetailForShipper(deliveryId, shipperId)
                .orElseThrow(() -> new DomainException("DELIVERY_NOT_FOUND", "Không tìm thấy chuyến giao"));
        return view.withActions(actionsFor(DeliveryStatus.valueOf(view.status())));
    }

    /** Thao tác shipper làm được ở mỗi trạng thái (khớp với bảng chuyển của {@link DeliveryStatus}). */
    static List<String> actionsFor(DeliveryStatus status) {
        return switch (status) {
            case AWAITING_PICKUP -> List.of(PICK_UP);
            case IN_TRANSIT -> List.of(DELIVER, RETURN);
            default -> List.of();
        };
    }

    private static String parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return Arrays.stream(DeliveryStatus.values())
                .filter(s -> s.name().equals(status))
                .findFirst()
                .map(Enum::name)
                .orElseThrow(() -> new DomainException("DELIVERY_STATUS_INVALID", "Trạng thái giao hàng không hợp lệ"));
    }
}
