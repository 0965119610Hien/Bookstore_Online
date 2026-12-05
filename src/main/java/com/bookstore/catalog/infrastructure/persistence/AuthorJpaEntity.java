package com.bookstore.catalog.infrastructure.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(schema = "catalog", name = "authors")
class AuthorJpaEntity {
    @Id UUID id;
    String name;
    String bio;
    @Version Integer version;

    protected AuthorJpaEntity() {}
}
