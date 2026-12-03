package com.bookstore.ordering.domain.cart;

import java.util.Optional;
import java.util.UUID;

public interface CartRepository {
    Optional<Cart> findByCustomerId(UUID customerId);

    void save(Cart cart);
}
