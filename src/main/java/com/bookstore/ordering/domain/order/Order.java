package com.bookstore.ordering.domain.order;

import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderDelivered;
import com.bookstore.ordering.OrderFailed;
import com.bookstore.ordering.OrderRejected;
import com.bookstore.ordering.OrderReturned;
import com.bookstore.ordering.OrderShipping;
import com.bookstore.ordering.domain.Limits;
import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Đơn hàng (aggregate root): gồm các {@link OrderLine}, ảnh chụp địa chỉ và lịch sử trạng thái.
 * Mọi thay đổi đi qua các hành vi bên dưới; chuyển trạng thái do {@link OrderStatus} kiểm tra.
 */
public class Order extends AggregateRoot {
    private final OrderId id;
    private final OrderNumber orderNo;
    private final UUID customerId;
    private final PaymentMethod paymentMethod;
    private final ShippingAddress shippingAddress;
    private final List<OrderLine> lines;
    private final long subtotal;
    private final long shippingFee;
    private final String note;
    private final Instant placedAt;
    private final List<StatusChange> history;
    private final Integer version;

    private OrderStatus status;
    private String reason;
    private UUID handledBy;
    private UUID shipperId;
    private Instant confirmedAt;
    private Instant deliveredAt;

    private Order(OrderId id, OrderNumber orderNo, UUID customerId, OrderStatus status, PaymentMethod paymentMethod,
                  ShippingAddress shippingAddress, List<OrderLine> lines, long subtotal, long shippingFee, String note,
                  String reason, UUID handledBy, UUID shipperId, Instant placedAt, Instant confirmedAt,
                  Instant deliveredAt, List<StatusChange> history, Integer version) {
        this.id = Objects.requireNonNull(id);
        this.orderNo = Objects.requireNonNull(orderNo);
        this.customerId = Objects.requireNonNull(customerId);
        this.status = Objects.requireNonNull(status);
        this.paymentMethod = Objects.requireNonNull(paymentMethod);
        this.shippingAddress = Objects.requireNonNull(shippingAddress);
        this.lines = List.copyOf(lines);
        this.subtotal = subtotal;
        this.shippingFee = shippingFee;
        this.note = note;
        this.reason = reason;
        this.handledBy = handledBy;
        this.shipperId = shipperId;
        this.placedAt = Objects.requireNonNull(placedAt);
        this.confirmedAt = confirmedAt;
        this.deliveredAt = deliveredAt;
        this.history = new ArrayList<>(history);
        this.version = version;
    }

    /** Khách đặt đơn: PENDING. Tổng tiền tính từ các dòng, không nhận từ bên ngoài. */
    public static Order place(OrderId id, OrderNumber orderNo, UUID customerId, List<OrderLine> lines,
                              ShippingAddress shippingAddress, long shippingFee, String note, Instant now) {
        if (lines == null || lines.isEmpty()) {
            throw new DomainException("ORDER_EMPTY", "Đơn hàng phải có ít nhất một sách");
        }
        if (shippingFee < 0) {
            throw new DomainException("ORDER_SHIPPING_FEE_INVALID", "Phí giao hàng không hợp lệ");
        }
        long distinctBooks = lines.stream().map(OrderLine::bookId).distinct().count();
        if (distinctBooks != lines.size()) {
            throw new DomainException("ORDER_DUPLICATE_BOOK", "Mỗi sách chỉ xuất hiện một lần trong đơn");
        }
        long subtotal = lines.stream().mapToLong(OrderLine::lineTotal).sum();
        var order = new Order(id, orderNo, customerId, OrderStatus.PENDING, PaymentMethod.CASH, shippingAddress,
                lines, subtotal, shippingFee, Limits.optionalNote(note), null, null, null, now, null, null,
                List.of(), null);
        order.history.add(StatusChange.record(null, OrderStatus.PENDING,
                new Actor(customerId, ActorRole.CUSTOMER), null, now));
        return order;
    }

    /** Chỉ mapper dùng: dựng lại từ DB, không kiểm tra, không phát sự kiện. */
    public static Order restore(OrderId id, OrderNumber orderNo, UUID customerId, OrderStatus status,
                                PaymentMethod paymentMethod, ShippingAddress shippingAddress, List<OrderLine> lines,
                                long subtotal, long shippingFee, String note, String reason, UUID handledBy,
                                UUID shipperId, Instant placedAt, Instant confirmedAt, Instant deliveredAt,
                                List<StatusChange> history, Integer version) {
        return new Order(id, orderNo, customerId, status, paymentMethod, shippingAddress, lines, subtotal,
                shippingFee, note, reason, handledBy, shipperId, placedAt, confirmedAt, deliveredAt, history, version);
    }

    // ---------------------------------------------------------------- NVBH / Admin

    public void confirm(Actor staff, UUID shipperId, Instant now) {
        requireStaff(staff);
        Objects.requireNonNull(shipperId, "shipperId");
        moveTo(OrderStatus.CONFIRMED, staff, null, now);
        this.handledBy = staff.id();
        this.shipperId = shipperId;
        this.confirmedAt = now;
        register(new OrderConfirmed(id.value(), orderNo.value(), customerId, shipperId,
                shippingAddress.receiverName(), shippingAddress.receiverPhone(), shippingAddress.fullAddress(),
                total(), now));
    }

    public void reject(Actor staff, String reason, Instant now) {
        requireStaff(staff);
        var why = moveTo(OrderStatus.REJECTED, staff, reason, now);
        this.handledBy = staff.id();
        register(new OrderRejected(id.value(), orderNo.value(), why, now));
    }

    /** NVBH hủy khi PENDING hoặc CONFIRMED (chưa giao cho shipper). */
    public void cancelByStaff(Actor staff, String reason, Instant now) {
        requireStaff(staff);
        cancel(staff, reason, now);
        this.handledBy = staff.id();
    }

    /** NVBH quyết định giao không thành công khi đang SHIPPING. */
    public void markFailed(Actor staff, String reason, Instant now) {
        requireStaff(staff);
        var why = moveTo(OrderStatus.FAILED, staff, reason, now);
        this.handledBy = staff.id();
        register(new OrderFailed(id.value(), orderNo.value(), why, now));
    }

    // ---------------------------------------------------------------- Khách hàng

    /** Khách chỉ hủy được đơn của mình khi còn PENDING. */
    public void cancelByCustomer(UUID customerId, String reason, Instant now) {
        if (!isOwnedBy(customerId)) {
            throw new DomainException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng");
        }
        if (status != OrderStatus.PENDING) {
            throw new DomainException("ORDER_CANNOT_CANCEL",
                    "Chỉ hủy được đơn đang chờ xác nhận. Đơn đã xác nhận vui lòng liên hệ cửa hàng.");
        }
        cancel(new Actor(customerId, ActorRole.CUSTOMER), reason, now);
    }

    // ---------------------------------------------------------------- Shipper (qua OrderFulfillmentPort)

    public void markShipping(UUID shipperId, Instant now) {
        requireAssignedShipper(shipperId);
        moveTo(OrderStatus.SHIPPING, new Actor(shipperId, ActorRole.SHIPPER), null, now);
        register(new OrderShipping(id.value(), orderNo.value(), shipperId, now));
    }

    public void markDelivered(UUID shipperId, Instant now) {
        requireAssignedShipper(shipperId);
        moveTo(OrderStatus.DELIVERED, new Actor(shipperId, ActorRole.SHIPPER), null, now);
        this.deliveredAt = now;
        register(new OrderDelivered(id.value(), orderNo.value(), shipperId, total(), now));
    }

    public void markReturned(UUID shipperId, String reason, Instant now) {
        requireAssignedShipper(shipperId);
        var why = moveTo(OrderStatus.RETURNED, new Actor(shipperId, ActorRole.SHIPPER), reason, now);
        register(new OrderReturned(id.value(), orderNo.value(), shipperId, why, now));
    }

    // ---------------------------------------------------------------- nội bộ

    private void cancel(Actor actor, String reason, Instant now) {
        var previous = status;
        var why = moveTo(OrderStatus.CANCELLED, actor, reason, now);
        register(new OrderCancelled(id.value(), orderNo.value(), previous.name(), why, now));
    }

    /** Kiểm tra chuyển trạng thái, lý do, ghi lịch sử. Trả về lý do đã chuẩn hóa (hoặc null). */
    private String moveTo(OrderStatus target, Actor actor, String reason, Instant now) {
        var from = status;
        status.transitionTo(target);
        var why = target.requiresReason() ? Limits.requireReason(reason) : null;
        this.status = target;
        if (why != null) this.reason = why;
        history.add(StatusChange.record(from, target, actor, why, now));
        return why;
    }

    private static void requireStaff(Actor actor) {
        if (actor == null || !actor.role().isStaff()) {
            throw new DomainException("ORDER_FORBIDDEN_ACTOR", "Chỉ nhân viên bán hàng hoặc quản trị viên được thực hiện");
        }
    }

    private void requireAssignedShipper(UUID shipperId) {
        if (this.shipperId == null || !this.shipperId.equals(shipperId)) {
            throw new DomainException("ORDER_WRONG_SHIPPER", "Đơn này không được giao cho shipper này");
        }
    }

    public boolean isOwnedBy(UUID customerId) {
        return this.customerId.equals(customerId);
    }

    public long total() {
        return subtotal + shippingFee;
    }

    public OrderId id() { return id; }
    public OrderNumber orderNo() { return orderNo; }
    public UUID customerId() { return customerId; }
    public OrderStatus status() { return status; }
    public PaymentMethod paymentMethod() { return paymentMethod; }
    public ShippingAddress shippingAddress() { return shippingAddress; }
    public List<OrderLine> lines() { return lines; }
    public long subtotal() { return subtotal; }
    public long shippingFee() { return shippingFee; }
    public String note() { return note; }
    public String reason() { return reason; }
    public UUID handledBy() { return handledBy; }
    public UUID shipperId() { return shipperId; }
    public Instant placedAt() { return placedAt; }
    public Instant confirmedAt() { return confirmedAt; }
    public Instant deliveredAt() { return deliveredAt; }
    public List<StatusChange> history() { return List.copyOf(history); }
    public Integer version() { return version; }
}
