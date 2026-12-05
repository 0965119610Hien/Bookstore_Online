package com.bookstore.inventory.infrastructure.persistence;

import com.bookstore.inventory.domain.StockLevel;
import com.bookstore.inventory.domain.StockMovement;
import com.bookstore.inventory.domain.StockStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcStockStore implements StockStore {
    private static final RowMapper<Line> LINE = (row, index) ->
            new Line(row.getObject("book_id", UUID.class), row.getInt("quantity"));
    private final NamedParameterJdbcTemplate jdbc;

    JdbcStockStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public StockLevel level(UUID bookId) {
        return jdbc.query("""
                SELECT on_hand, reserved FROM inventory.stock_items WHERE book_id = :bookId
                """, Map.of("bookId", bookId), (row, index) ->
                    new StockLevel(bookId, row.getInt("on_hand"), row.getInt("reserved")))
                .stream().findFirst().orElseGet(() -> new StockLevel(bookId, 0, 0));
    }

    @Override
    public Map<UUID, Integer> available(Collection<UUID> bookIds) {
        if (bookIds.isEmpty()) {
            return Map.of();
        }
        var quantities = new HashMap<UUID, Integer>();
        bookIds.forEach(id -> quantities.put(id, 0));
        jdbc.query("""
                SELECT book_id, on_hand - reserved AS available
                FROM inventory.stock_items WHERE book_id IN (:ids)
                """, Map.of("ids", quantities.keySet()), row -> {
            quantities.put(row.getObject("book_id", UUID.class), row.getInt("available"));
        });
        return Map.copyOf(quantities);
    }

    @Override
    public Map<UUID, Integer> inStock() {
        var quantities = new HashMap<UUID, Integer>();
        jdbc.query("""
                SELECT book_id, on_hand - reserved AS available
                FROM inventory.stock_items WHERE on_hand > reserved
                """, row -> {
            quantities.put(row.getObject("book_id", UUID.class), row.getInt("available"));
        });
        return quantities;
    }

    @Override
    public void initialize(UUID bookId, Instant now) {
        jdbc.update("""
                INSERT INTO inventory.stock_items (book_id, updated_at)
                VALUES (:bookId, :now) ON CONFLICT (book_id) DO NOTHING
                """, Map.of("bookId", bookId, "now", Timestamp.from(now)));
    }

    @Override
    public boolean apply(UUID bookId, int onHandDelta, int reservedDelta, Instant now) {
        return jdbc.update("""
                UPDATE inventory.stock_items
                SET on_hand = on_hand + :onHandDelta, reserved = reserved + :reservedDelta,
                    version = version + 1, updated_at = :now
                WHERE book_id = :bookId
                  AND reserved::bigint + :reservedDelta >= 0
                  AND on_hand::bigint + :onHandDelta
                    BETWEEN reserved::bigint + :reservedDelta AND 2147483647
                """, Map.of("bookId", bookId, "onHandDelta", onHandDelta, "reservedDelta", reservedDelta,
                "now", Timestamp.from(now))) == 1;
    }

    @Override
    public void saveHold(UUID orderId, Line line, Instant now) {
        jdbc.update("""
                INSERT INTO inventory.stock_reservations (id, order_id, book_id, quantity, created_at)
                VALUES (:id, :orderId, :bookId, :quantity, :now)
                """, Map.of("id", UUID.randomUUID(), "orderId", orderId, "bookId", line.bookId(),
                "quantity", line.quantity(), "now", Timestamp.from(now)));
    }

    @Override
    public List<Line> transitionHeld(UUID orderId, HeldAction action) {
        return jdbc.query("""
                UPDATE inventory.stock_reservations SET status = :action
                WHERE order_id = :orderId AND status = 'HELD'
                RETURNING book_id, quantity
                """, Map.of("orderId", orderId, "action", action.name()), LINE);
    }

    @Override
    public List<Line> markRestocked(UUID orderId, Instant now) {
        return jdbc.query("""
                UPDATE inventory.stock_reservations SET restocked_at = :now
                WHERE order_id = :orderId AND status = 'COMMITTED' AND restocked_at IS NULL
                RETURNING book_id, quantity
                """, Map.of("orderId", orderId, "now", Timestamp.from(now)), LINE);
    }

    @Override
    public void append(StockMovement movement) {
        jdbc.update("""
                INSERT INTO inventory.stock_movements
                    (id, book_id, type, quantity, reference_type, reference_id, note, created_by, created_at)
                VALUES (:id, :bookId, :type, :quantity, :referenceType, :referenceId, :note, :actor, :now)
                """, new MapSqlParameterSource()
                .addValue("id", movement.id()).addValue("bookId", movement.bookId())
                .addValue("type", movement.type().name()).addValue("quantity", movement.quantity())
                .addValue("referenceType", movement.referenceType()).addValue("referenceId", movement.referenceId())
                .addValue("note", movement.note()).addValue("actor", movement.createdBy())
                .addValue("now", Timestamp.from(movement.createdAt())));
    }
}
