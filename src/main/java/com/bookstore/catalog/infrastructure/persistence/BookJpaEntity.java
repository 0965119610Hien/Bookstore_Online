package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.BookStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(schema = "catalog", name = "books")
class BookJpaEntity {
    @Id UUID id;
    String isbn;
    String title;
    String slug;
    String description;
    long price;
    @Column(name = "cover_url") String coverUrl;
    @Column(name = "publisher_id") UUID publisherId;
    @Column(name = "publish_year") Short publishYear;
    Integer pages;
    @Enumerated(EnumType.STRING) BookStatus status;
    @Column(name = "rating_avg", precision = 2, scale = 1) BigDecimal ratingAvg;
    @Column(name = "rating_count") int ratingCount;
    @Column(name = "created_at") Instant createdAt;
    @Column(name = "updated_at") Instant updatedAt;
    @Version Integer version;

    @ElementCollection
    @CollectionTable(schema = "catalog", name = "book_authors", joinColumns = @JoinColumn(name = "book_id"))
    @Column(name = "author_id", nullable = false)
    @BatchSize(size = 50)
    Set<UUID> authorIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "catalog", name = "book_categories", joinColumns = @JoinColumn(name = "book_id"))
    @Column(name = "category_id", nullable = false)
    @BatchSize(size = 50)
    Set<UUID> categoryIds = new HashSet<>();

    protected BookJpaEntity() {}
}
