package com.bookstore.review.infrastructure.persistence;

import com.bookstore.review.application.query.CustomerReviewView;
import com.bookstore.review.application.query.PublicReviewView;
import com.bookstore.review.application.query.StaffReviewView;
import com.bookstore.review.domain.ReviewRepository.RatingTotals;
import com.bookstore.review.domain.ReviewStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReviewJpaRepository extends JpaRepository<ReviewJpaEntity, UUID> {
    Optional<ReviewJpaEntity> findByOrderLineIdAndUserId(UUID orderLineId, UUID userId);

    @Query("""
            select new com.bookstore.review.domain.ReviewRepository$RatingTotals(coalesce(sum(r.rating), 0L), count(r))
            from ReviewJpaEntity r where r.bookId = :bookId and r.status = :status
            """)
    RatingTotals ratingTotals(UUID bookId, ReviewStatus status);

    @Query("select distinct r.bookId from ReviewJpaEntity r")
    List<UUID> reviewedBookIds();

    @Query("""
            select new com.bookstore.review.application.query.PublicReviewView(
                r.id, r.rating, r.comment, r.createdAt)
            from ReviewJpaEntity r where r.bookId = :bookId and r.status = :status
            """)
    Page<PublicReviewView> findPublicViews(UUID bookId, ReviewStatus status, Pageable pageable);

    @Query("""
            select new com.bookstore.review.application.query.StaffReviewView(
                r.id, r.bookId, r.userId, r.orderLineId, r.rating, r.comment, cast(r.status as String),
                r.hiddenBy, r.hiddenReason, r.hiddenAt, r.createdAt, r.updatedAt)
            from ReviewJpaEntity r where (:status is null or r.status = :status)
            """)
    Page<StaffReviewView> findStaffViews(ReviewStatus status, Pageable pageable);

    @Query("""
            select new com.bookstore.review.application.query.CustomerReviewView(
                r.id, r.rating, r.comment, cast(r.status as String))
            from ReviewJpaEntity r where r.orderLineId = :orderLineId and r.userId = :userId
            """)
    Optional<CustomerReviewView> findCustomerView(UUID orderLineId, UUID userId);
}
