package com.bookstore.catalog.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(schema = "catalog", name = "categories")
class CategoryJpaEntity {
    @Id UUID id;
    String name;
    String slug;
    @Column(name = "parent_id") UUID parentId;
    @Version Integer version;

    protected CategoryJpaEntity() {}
}
