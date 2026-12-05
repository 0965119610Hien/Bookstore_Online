package com.bookstore.review.infrastructure.persistence;

import com.bookstore.review.application.query.CustomerReviewView;
import com.bookstore.review.application.query.PublicReviewView;
import com.bookstore.review.application.query.ReviewQueries;
import com.bookstore.review.application.query.StaffReviewView;
import com.bookstore.review.domain.ReviewStatus;
import com.bookstore.shared.domain.DomainException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
class JpaReviewQueries implements ReviewQueries {
    private final ReviewJpaRepository jpa;

    JpaReviewQueries(ReviewJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Page<PublicReviewView> findVisible(UUID bookId, Pageable pageable) {
        return jpa.findPublicViews(bookId, ReviewStatus.VISIBLE, pageable);
    }

    @Override
    public Page<StaffReviewView> findForStaff(String status, Pageable pageable) {
        return jpa.findStaffViews(parseStatus(status), pageable);
    }

    private ReviewStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ReviewStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("REVIEW_INVALID_STATUS", "Trạng thái đánh giá phải là VISIBLE hoặc HIDDEN");
        }
    }

    @Override
    public Optional<CustomerReviewView> findOwned(UUID orderLineId, UUID userId) {
        return jpa.findCustomerView(orderLineId, userId);
    }
}
