package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.BookStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface BookJpaRepository extends JpaRepository<BookJpaEntity, UUID>, JpaSpecificationExecutor<BookJpaEntity> {
    Optional<BookJpaEntity> findBySlugAndStatus(String slug, BookStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BookJpaEntity b where b.id = :id")
    Optional<BookJpaEntity> findLockedById(UUID id);
}
