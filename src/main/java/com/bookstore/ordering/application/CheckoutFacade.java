package com.bookstore.ordering.application;

import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.ReservationLine;
import com.bookstore.inventory.StockReservationPort;
import com.bookstore.ordering.domain.cart.CartRepository;
import com.bookstore.ordering.domain.order.OrderFactory;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderNumberGenerator;
import com.bookstore.ordering.domain.order.OrderRepository;
import com.bookstore.ordering.domain.order.ShippingAddress;
import com.bookstore.ordering.domain.rule.CheckoutIssue;
import com.bookstore.ordering.domain.rule.IssueType;
import com.bookstore.ordering.domain.rule.PlacementContext;
import com.bookstore.ordering.domain.rule.PlacementRules;
import com.bookstore.profile.AddressQueryPort;
import com.bookstore.profile.AddressSnapshot;
import com.bookstore.shared.domain.DomainException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Đặt đơn (Facade): gom các bước thành một lời gọi, tất cả trong một giao dịch:
 * kiểm tra (chuỗi PlacementRule) → chốt giá, chụp địa chỉ (OrderFactory) → lưu đơn → giữ chỗ kho → làm trống giỏ.
 * Giữ chỗ lỗi thì cả giao dịch rollback, không có đơn nào được tạo.
 */
@Service
public class CheckoutFacade {
    private final CartRepository carts;
    private final OrderRepository orders;
    private final OrderNumberGenerator orderNumbers;
    private final OrderFactory orderFactory;
    private final CatalogTranslator catalog;
    private final StockReservationPort stock;
    private final AddressQueryPort addresses;
    private final CartService cartService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CheckoutFacade(CartRepository carts, OrderRepository orders, OrderNumberGenerator orderNumbers,
                          OrderFactory orderFactory, CatalogTranslator catalog, StockReservationPort stock,
                          AddressQueryPort addresses, CartService cartService, ApplicationEventPublisher events,
                          Clock clock) {
        this.carts = carts;
        this.orders = orders;
        this.orderNumbers = orderNumbers;
        this.orderFactory = orderFactory;
        this.catalog = catalog;
        this.stock = stock;
        this.addresses = addresses;
        this.cartService = cartService;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CheckoutPreview preview(UUID customerId) {
        var cart = cartService.getCart(customerId);
        var addressBook = addresses.listAddresses(customerId).stream().map(CheckoutFacade::toView).toList();
        return new CheckoutPreview(cart, addressBook, "CASH");
    }

    @Transactional
    public PlacedOrder placeOrder(PlaceOrderCommand command) {
        var now = clock.instant();
        var cart = carts.findByCustomerId(command.customerId())
                .filter(c -> !c.isEmpty())
                .orElseThrow(() -> new CheckoutRejectedException(List.of(CheckoutIssueView.from(
                        CheckoutIssue.ofCart(IssueType.CART_EMPTY, "Giỏ hàng đang trống")))));

        var bookIds = cart.items().stream().map(i -> i.bookId()).toList();
        var offers = CatalogTranslator.offers(catalog.snapshots(bookIds));
        var available = stock.availableQuantities(bookIds);
        var totals = orderFactory.quote(cart, offers);

        var context = PlacementRules.evaluate(
                new PlacementContext(cart, offers, available, command.expectedTotal(), totals.total()));
        if (context.onlyPriceChanged()) {
            throw new OrderPriceChangedException(totals.total());
        }
        if (context.hasIssues()) {
            throw new CheckoutRejectedException(context.issues().stream()
                    .filter(i -> i.type() != IssueType.PRICE_CHANGED)
                    .map(CheckoutIssueView::from).toList());
        }

        var address = addresses.findAddress(command.customerId(), command.addressId())
                .orElseThrow(() -> new DomainException("ORDER_ADDRESS_NOT_FOUND",
                        "Không tìm thấy địa chỉ giao hàng, vui lòng chọn lại"));

        var order = orderFactory.fromCart(OrderId.newId(), orderNumbers.next(now), cart, offers,
                new ShippingAddress(address.receiverName(), address.receiverPhone(), address.fullAddress()),
                command.note(), now);
        orders.save(order); // flush: stock_reservations có FK tới orders

        try {
            stock.reserve(order.id().value(), order.lines().stream()
                    .map(l -> new ReservationLine(l.bookId(), l.quantity())).toList());
        } catch (OutOfStockException e) {
            // Người khác vừa đặt mất phần tồn cuối cùng: rollback cả đơn, báo đúng sách
            throw new CheckoutRejectedException(List.of(new CheckoutIssueView(e.bookId(),
                    offers.containsKey(e.bookId()) ? offers.get(e.bookId()).title() : null,
                    IssueType.OUT_OF_STOCK.name(),
                    e.available() == 0 ? "Sách vừa hết hàng" : "Chỉ còn " + e.available() + " cuốn",
                    e.available())));
        }

        cart.clear(now);
        carts.save(cart);
        order.pullEvents().forEach(events::publishEvent);
        return new PlacedOrder(order.id().value(), order.orderNo().value(), order.total());
    }

    private static AddressView toView(AddressSnapshot a) {
        return new AddressView(a.id(), a.receiverName(), a.receiverPhone(), a.fullAddress(), a.isDefault());
    }
}
