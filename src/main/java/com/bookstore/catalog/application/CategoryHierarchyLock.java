package com.bookstore.catalog.application;

/** Tuần tự hóa cập nhật cây danh mục trong giao dịch của use case. */
public interface CategoryHierarchyLock {
    void lock();
}
