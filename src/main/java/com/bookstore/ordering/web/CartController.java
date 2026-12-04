package com.bookstore.ordering.web;

import com.bookstore.ordering.application.CartService;
import com.bookstore.ordering.application.CartView;
import com.bookstore.ordering.web.dto.AddCartItemRequest;
import com.bookstore.ordering.web.dto.UpdateCartItemRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Giỏ hàng của khách đang đăng nhập. Mọi thao tác trả về giỏ sau khi đổi. */
@RestController
@RequestMapping("/api/cart")
@PreAuthorize("hasRole('CUSTOMER')")
class CartController {
    private final CartService carts;

    CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping
    CartView get() {
        return carts.getCart(CurrentUser.get().id());
    }

    @PostMapping("/items")
    CartView add(@Valid @RequestBody AddCartItemRequest request) {
        return carts.addItem(CurrentUser.get().id(), request.bookId(), request.quantity());
    }

    @PutMapping("/items/{bookId}")
    CartView update(@PathVariable UUID bookId, @Valid @RequestBody UpdateCartItemRequest request) {
        return carts.changeQuantity(CurrentUser.get().id(), bookId, request.quantity());
    }

    @DeleteMapping("/items/{bookId}")
    CartView remove(@PathVariable UUID bookId) {
        return carts.removeItem(CurrentUser.get().id(), bookId);
    }

    @DeleteMapping
    CartView clear() {
        return carts.clear(CurrentUser.get().id());
    }
}
