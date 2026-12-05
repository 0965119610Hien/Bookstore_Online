package com.bookstore.catalog.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(schema = "catalog", name = "publishers")
class PublisherJpaEntity {
    @Id UUID id;
    String name;
    @Version Integer version;

    protected PublisherJpaEntity() {}
}
