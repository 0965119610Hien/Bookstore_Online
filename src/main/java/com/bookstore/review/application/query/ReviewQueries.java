package com.bookstore.review.application.query;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReviewQueries {
    Page<PublicReviewView> findVisible(UUID bookId, Pageable pageable);
    Page<StaffReviewView> findForStaff(String status, Pageable pageable);
    Optional<CustomerReviewView> findOwned(UUID orderLineId, UUID userId);
}
