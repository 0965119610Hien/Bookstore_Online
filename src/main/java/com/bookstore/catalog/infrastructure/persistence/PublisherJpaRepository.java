package com.bookstore.catalog.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PublisherJpaRepository extends JpaRepository<PublisherJpaEntity, UUID> {}
