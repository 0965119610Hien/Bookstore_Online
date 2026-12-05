package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.application.CategoryHierarchyLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class PostgresCategoryHierarchyLock implements CategoryHierarchyLock {
    private final JdbcTemplate jdbc;

    PostgresCategoryHierarchyLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lock() {
        // Hai lần đổi cha đồng thời phải kiểm tra cây theo thứ tự, còn các truy vấn đọc vẫn chạy.
        jdbc.execute("LOCK TABLE catalog.categories IN SHARE ROW EXCLUSIVE MODE");
    }
}
