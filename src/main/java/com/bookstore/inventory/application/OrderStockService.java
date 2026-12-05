package com.bookstore.inventory.application;

import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.ReservationLine;
import com.bookstore.inventory.domain.MovementType;
import com.bookstore.inventory.domain.StockMovement;
import com.bookstore.inventory.domain.StockStore;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OrderStockService {
    private final StockStore stock;
    private final Clock clock;

    public OrderStockService(StockStore stock, Clock clock) {
        this.stock = stock;
        this.clock = clock;
    }

    public void reserve(UUID orderId, List<ReservationLine> lines) {
        var now = clock.instant();
        for (var line : lines.stream().sorted(Comparator.comparing(ReservationLine::bookId)).toList()) {
            if (line.quantity() <= 0) {
                throw new DomainException("STOCK_QUANTITY_INVALID", "Số lượng giữ chỗ phải lớn hơn 0");
            }
            if (!stock.apply(line.bookId(), 0, line.quantity(), now)) {
                throw new OutOfStockException(line.bookId(), line.quantity(), stock.level(line.bookId()).available());
            }
            stock.saveHold(orderId, new StockStore.Line(line.bookId(), line.quantity()), now);
        }
    }

    public void release(UUID orderId) {
        var now = clock.instant();
        for (var line : ordered(stock.transitionHeld(orderId, StockStore.HeldAction.RELEASED))) {
            apply(line.bookId(), 0, -line.quantity(), now);
        }
    }

    public void commit(UUID orderId) {
        var now = clock.instant();
        for (var line : ordered(stock.transitionHeld(orderId, StockStore.HeldAction.COMMITTED))) {
            apply(line.bookId(), -line.quantity(), -line.quantity(), now);
            stock.append(StockMovement.order(line.bookId(), MovementType.SALE_OUT, line.quantity(), orderId, now));
        }
    }

    public void restock(UUID orderId) {
        var now = clock.instant();
        for (var line : ordered(stock.markRestocked(orderId, now))) {
            apply(line.bookId(), line.quantity(), 0, now);
            stock.append(StockMovement.order(line.bookId(), MovementType.RETURN_IN, line.quantity(), orderId, now));
        }
    }

    @Transactional(readOnly = true)
    public Map<UUID, Integer> availableQuantities(Collection<UUID> bookIds) {
        return stock.available(bookIds);
    }

    private void apply(UUID bookId, int onHandDelta, int reservedDelta, Instant now) {
        if (!stock.apply(bookId, onHandDelta, reservedDelta, now)) {
            throw new DomainException("STOCK_UPDATE_INVALID", "Không thể cập nhật tồn kho cho đơn hàng");
        }
    }

    private static List<StockStore.Line> ordered(List<StockStore.Line> lines) {
        // Các đơn nhiều sách giữ khóa dòng tồn theo cùng thứ tự.
        return lines.stream().sorted(Comparator.comparing(StockStore.Line::bookId)).toList();
    }
}
