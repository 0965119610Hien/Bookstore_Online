package com.bookstore.inventory.application.query;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StockMovementQueries {
    Page<MovementView> findByBook(UUID bookId, Pageable pageable);
}
