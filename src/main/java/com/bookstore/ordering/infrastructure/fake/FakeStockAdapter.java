package com.bookstore.ordering.infrastructure.fake;

import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.ReservationLine;
import com.bookstore.inventory.StockReservationPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tồn kho trong bộ nhớ: mỗi sách 20 cuốn, riêng b004 chỉ 2 cuốn để thử hết hàng.
 * Không tham gia giao dịch DB (rollback không hoàn lại số đã giữ), chỉ để chạy thử.
 */
@Component
@Profile("fake-ports")
class FakeStockAdapter implements StockReservationPort {
    private final Map<UUID, Integer> onHand = new HashMap<>();
    private final Map<UUID, Integer> reserved = new HashMap<>();
    private final Map<UUID, List<ReservationLine>> reservations = new HashMap<>();
    private final Map<UUID, Boolean> committed = new HashMap<>();

    FakeStockAdapter() {
        FakeBookQueryAdapter.BOOKS.forEach(b -> onHand.put(b.id(), 20));
        onHand.put(UUID.fromString("00000000-0000-0000-0000-00000000b004"), 2);
    }

    private int available(UUID bookId) {
        return onHand.getOrDefault(bookId, 0) - reserved.getOrDefault(bookId, 0);
    }

    @Override
    public synchronized void reserve(UUID orderId, List<ReservationLine> lines) {
        for (var line : lines) {
            if (available(line.bookId()) < line.quantity()) {
                throw new OutOfStockException(line.bookId(), line.quantity(), available(line.bookId()));
            }
        }
        lines.forEach(l -> reserved.merge(l.bookId(), l.quantity(), Integer::sum));
        reservations.put(orderId, List.copyOf(lines));
    }

    @Override
    public synchronized void release(UUID orderId) {
        var lines = reservations.remove(orderId);
        if (lines != null) lines.forEach(l -> reserved.merge(l.bookId(), -l.quantity(), Integer::sum));
    }

    @Override
    public synchronized void commit(UUID orderId) {
        var lines = reservations.get(orderId);
        if (lines == null) return;
        lines.forEach(l -> {
            reserved.merge(l.bookId(), -l.quantity(), Integer::sum);
            onHand.merge(l.bookId(), -l.quantity(), Integer::sum);
        });
        committed.put(orderId, true);
    }

    @Override
    public synchronized void restock(UUID orderId) {
        var lines = reservations.remove(orderId);
        if (lines != null && committed.remove(orderId) != null) {
            lines.forEach(l -> onHand.merge(l.bookId(), l.quantity(), Integer::sum));
        }
    }

    @Override
    public synchronized Map<UUID, Integer> availableQuantities(Collection<UUID> bookIds) {
        var result = new HashMap<UUID, Integer>();
        bookIds.forEach(id -> result.put(id, Math.max(available(id), 0)));
        return result;
    }
}
