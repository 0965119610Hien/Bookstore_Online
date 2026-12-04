package com.bookstore.ordering.web;

import com.bookstore.ordering.application.CheckoutFacade;
import com.bookstore.ordering.application.CheckoutPreview;
import com.bookstore.ordering.application.CustomerOrderService;
import com.bookstore.ordering.application.PlaceOrderCommand;
import com.bookstore.ordering.application.PlacedOrder;
import com.bookstore.ordering.application.query.OrderDetailView;
import com.bookstore.ordering.application.query.OrderQueryService;
import com.bookstore.ordering.application.query.OrderSummaryView;
import com.bookstore.ordering.web.dto.PlaceOrderRequest;
import com.bookstore.ordering.web.dto.ReasonRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Thanh toán và đơn hàng của khách đang đăng nhập. */
@RestController
@PreAuthorize("hasRole('CUSTOMER')")
class CustomerOrderController {
    private final CheckoutFacade checkout;
    private final CustomerOrderService customerOrders;
    private final OrderQueryService queries;

    CustomerOrderController(CheckoutFacade checkout, CustomerOrderService customerOrders, OrderQueryService queries) {
        this.checkout = checkout;
        this.customerOrders = customerOrders;
        this.queries = queries;
    }

    @GetMapping("/api/checkout/preview")
    CheckoutPreview preview() {
        return checkout.preview(CurrentUser.get().id());
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    PlacedOrder place(@Valid @RequestBody PlaceOrderRequest request) {
        return checkout.placeOrder(new PlaceOrderCommand(CurrentUser.get().id(), request.addressId(),
                request.note(), request.expectedTotal()));
    }

    @GetMapping("/api/orders")
    PagedModel<OrderSummaryView> list(@RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "10") int size) {
        return new PagedModel<>(queries.myOrders(CurrentUser.get().id(), Pages.newestFirst(page, size)));
    }

    @GetMapping("/api/orders/{orderId}")
    OrderDetailView detail(@PathVariable UUID orderId) {
        return queries.myOrder(CurrentUser.get().id(), orderId);
    }

    @PostMapping("/api/orders/{orderId}/cancel")
    OrderDetailView cancel(@PathVariable UUID orderId, @Valid @RequestBody ReasonRequest request) {
        var user = CurrentUser.get();
        customerOrders.cancel(orderId, user.id(), request.reason());
        return queries.myOrder(user.id(), orderId);
    }
}
