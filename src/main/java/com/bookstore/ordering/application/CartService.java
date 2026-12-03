package com.bookstore.ordering.application;

import com.bookstore.inventory.StockReservationPort;
import com.bookstore.ordering.domain.Limits;
import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.cart.CartRepository;
import com.bookstore.ordering.domain.order.OrderFactory;
import com.bookstore.ordering.domain.rule.PlacementContext;
import com.bookstore.ordering.domain.rule.PlacementRules;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Giỏ hàng của khách: xem, thêm, sửa số lượng, xóa. */
@Service
public class CartService {
    private final CartRepository carts;
    private final CatalogTranslator catalog;
    private final StockReservationPort stock;
    private final OrderFactory orderFactory;
    private final Clock clock;

    public CartService(CartRepository carts, CatalogTranslator catalog, StockReservationPort stock,
                       OrderFactory orderFactory, Clock clock) {
        this.carts = carts;
        this.catalog = catalog;
        this.stock = stock;
        this.orderFactory = orderFactory;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CartView getCart(UUID customerId) {
        return carts.findByCustomerId(customerId)
                .map(this::toView)
                .orElseGet(() -> toView(Cart.createFor(customerId, clock.instant())));
    }

    @Transactional
    public CartView addItem(UUID customerId, UUID bookId, int quantity) {
        var cart = carts.findByCustomerId(customerId).orElseGet(() -> Cart.createFor(customerId, clock.instant()));
        requireAvailable(bookId, cart.quantityOf(bookId) + quantity);
        cart.addItem(bookId, quantity, clock.instant());
        carts.save(cart);
        return toView(cart);
    }

    @Transactional
    public CartView changeQuantity(UUID customerId, UUID bookId, int quantity) {
        var cart = carts.findByCustomerId(customerId).orElseThrow(CartService::itemNotFound);
        if (quantity > cart.quantityOf(bookId)) {
            requireAvailable(bookId, quantity); // giảm số lượng thì luôn cho phép
        }
        cart.changeQuantity(bookId, quantity, clock.instant());
        carts.save(cart);
        return toView(cart);
    }

    @Transactional
    public CartView removeItem(UUID customerId, UUID bookId) {
        var cart = carts.findByCustomerId(customerId).orElseThrow(CartService::itemNotFound);
        cart.removeItem(bookId, clock.instant());
        carts.save(cart);
        return toView(cart);
    }

    @Transactional
    public CartView clear(UUID customerId) {
        carts.findByCustomerId(customerId).ifPresent(cart -> {
            cart.clear(clock.instant());
            carts.save(cart);
        });
        return getCart(customerId);
    }

    /** Sách phải đang bán và đủ số lượng muốn có trong giỏ. */
    private void requireAvailable(UUID bookId, int wantedQuantity) {
        var snapshot = catalog.snapshots(List.of(bookId)).get(bookId);
        if (snapshot == null || !snapshot.active()) {
            throw new DomainException("CART_BOOK_UNAVAILABLE", "Sách không tồn tại hoặc đã ngừng bán");
        }
        if (wantedQuantity > Limits.MAX_QUANTITY_PER_BOOK) {
            throw new DomainException("CART_MAX_QUANTITY",
                    "Mỗi đầu sách chỉ mua tối đa " + Limits.MAX_QUANTITY_PER_BOOK + " cuốn");
        }
        int available = stock.availableQuantities(List.of(bookId)).getOrDefault(bookId, 0);
        if (wantedQuantity > available) {
            throw new DomainException("CART_OUT_OF_STOCK",
                    available == 0 ? "Sách đã hết hàng" : "Chỉ còn " + available + " cuốn trong kho");
        }
    }

    CartView toView(Cart cart) {
        var bookIds = cart.items().stream().map(i -> i.bookId()).toList();
        var snapshots = catalog.snapshots(bookIds);
        Map<UUID, Integer> available = bookIds.isEmpty() ? Map.of() : stock.availableQuantities(bookIds);
        var offers = CatalogTranslator.offers(snapshots);
        var totals = orderFactory.quote(cart, offers);

        var lines = cart.items().stream().map(item -> {
            var s = snapshots.get(item.bookId());
            long unitPrice = s != null ? s.price() : 0;
            return new CartView.Line(item.bookId(),
                    s != null ? s.title() : "Sách không còn tồn tại",
                    s != null ? s.slug() : null,
                    s != null ? s.coverUrl() : null,
                    unitPrice, item.quantity(), unitPrice * item.quantity(),
                    s != null && s.active(), available.getOrDefault(item.bookId(), 0));
        }).toList();

        var context = PlacementRules.evaluate(new PlacementContext(cart, offers, available, null, totals.total()));
        var issues = context.issues().stream().map(CheckoutIssueView::from).toList();
        int totalQuantity = cart.items().stream().mapToInt(i -> i.quantity()).sum();
        return new CartView(lines, totalQuantity, totals.subtotal(), totals.shippingFee(), totals.total(),
                totals.freeShippingThreshold(), Limits.MAX_QUANTITY_PER_BOOK, issues);
    }

    private static DomainException itemNotFound() {
        return new DomainException("CART_ITEM_NOT_FOUND", "Sách không có trong giỏ hàng");
    }
}
