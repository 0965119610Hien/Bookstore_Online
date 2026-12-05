package com.bookstore.inventory.application;

import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.domain.MovementType;
import com.bookstore.inventory.domain.StockMovement;
import com.bookstore.inventory.domain.StockStore;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockManagement {
    private final StockStore stock;
    private final Clock clock;

    public StockManagement(StockStore stock, Clock clock) {
        this.stock = stock;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StockView level(UUID bookId) {
        return StockView.from(stock.level(bookId));
    }

    @Transactional
    public StockView move(UUID bookId, String operation, int quantity, String note, UUID actor) {
        var type = MovementType.manual(operation);
        int delta = type.delta(quantity);
        var now = clock.instant();
        if (delta > 0) {
            stock.initialize(bookId, now);
        }
        if (!stock.apply(bookId, delta, 0, now)) {
            if (delta < 0) {
                throw new OutOfStockException(bookId, quantity, stock.level(bookId).available());
            }
            throw new DomainException("STOCK_LIMIT_EXCEEDED", "Số lượng tồn vượt giới hạn lưu trữ");
        }
        stock.append(StockMovement.manual(bookId, type, quantity, note, actor, now));
        return StockView.from(stock.level(bookId));
    }
}
