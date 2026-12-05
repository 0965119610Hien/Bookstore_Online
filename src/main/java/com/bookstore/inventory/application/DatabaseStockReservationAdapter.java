package com.bookstore.inventory.application;

import com.bookstore.inventory.ReservationLine;
import com.bookstore.inventory.StockReservationPort;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!fake-ports")
class DatabaseStockReservationAdapter implements StockReservationPort {
    private final OrderStockService stock;

    DatabaseStockReservationAdapter(OrderStockService stock) {
        this.stock = stock;
    }

    @Override public void reserve(UUID orderId, List<ReservationLine> lines) { stock.reserve(orderId, lines); }
    @Override public void release(UUID orderId) { stock.release(orderId); }
    @Override public void commit(UUID orderId) { stock.commit(orderId); }
    @Override public void restock(UUID orderId) { stock.restock(orderId); }
    @Override public Map<UUID, Integer> availableQuantities(Collection<UUID> bookIds) {
        return stock.availableQuantities(bookIds);
    }
}
