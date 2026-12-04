package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.cart.CartRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class JpaCartRepository implements CartRepository {
    private final CartJpaRepository jpa;

    JpaCartRepository(CartJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Cart> findByCustomerId(UUID customerId) {
        return jpa.findByUserId(customerId).map(CartMapper::toDomain);
    }

    @Override
    public void save(Cart cart) {
        jpa.save(CartMapper.toEntity(cart)); // giỏ cũ thì merge: dòng bị xóa khỏi giỏ được orphanRemoval xóa
    }
}
