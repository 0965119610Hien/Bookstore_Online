package com.bookstore.inventory.infrastructure.persistence;

import com.bookstore.inventory.application.query.MovementView;
import com.bookstore.inventory.application.query.StockMovementQueries;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JdbcStockMovementQueries implements StockMovementQueries {
    private final NamedParameterJdbcTemplate jdbc;

    JdbcStockMovementQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<MovementView> findByBook(UUID bookId, Pageable pageable) {
        var items = jdbc.query("""
                SELECT id, type, quantity, reference_type, reference_id, note, created_by, created_at
                FROM inventory.stock_movements WHERE book_id = :bookId
                ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset
                """, Map.of("bookId", bookId, "size", pageable.getPageSize(), "offset", pageable.getOffset()),
                (row, index) -> new MovementView(row.getObject("id", UUID.class), row.getString("type"),
                        row.getInt("quantity"), row.getString("reference_type"), row.getString("reference_id"),
                        row.getString("note"), row.getObject("created_by", UUID.class),
                        row.getTimestamp("created_at").toInstant()));
        var total = jdbc.queryForObject("""
                SELECT count(*) FROM inventory.stock_movements WHERE book_id = :bookId
                """, Map.of("bookId", bookId), Long.class);
        return new PageImpl<>(items, pageable, total);
    }
}
