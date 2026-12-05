package com.bookstore.review.web;

import com.bookstore.review.application.ReviewService;
import com.bookstore.review.application.query.CustomerReviewView;
import com.bookstore.review.web.dto.ReviewRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(CustomerReviewController.PATH)
@PreAuthorize("hasRole('CUSTOMER')")
class CustomerReviewController {
    static final String PATH = "/api/account/reviews/order-items";
    private final ReviewService reviews;

    CustomerReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/{orderLineId}")
    ResponseEntity<CustomerReviewView> find(@PathVariable UUID orderLineId) {
        return reviews.findForOrderLine(CurrentUser.get().id(), orderLineId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{orderLineId}")
    ResponseEntity<Void> create(@PathVariable UUID orderLineId, @RequestBody @Valid ReviewRequest request) {
        reviews.create(CurrentUser.get().id(), orderLineId, request.toCommand());
        return ResponseEntity.created(URI.create(PATH + "/" + orderLineId)).build();
    }

    @PutMapping("/{orderLineId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@PathVariable UUID orderLineId, @RequestBody @Valid ReviewRequest request) {
        reviews.edit(CurrentUser.get().id(), orderLineId, request.toCommand());
    }
}
