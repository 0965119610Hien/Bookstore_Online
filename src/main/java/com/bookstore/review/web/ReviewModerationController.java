package com.bookstore.review.web;

import com.bookstore.review.application.ReviewModerationService;
import com.bookstore.review.application.query.ReviewQueries;
import com.bookstore.review.application.query.StaffReviewView;
import com.bookstore.review.web.dto.ModerationRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/reviews")
@PreAuthorize("hasAnyRole('ADMIN', 'SALES_STAFF')")
class ReviewModerationController {
    private final ReviewQueries queries;
    private final ReviewModerationService moderation;

    ReviewModerationController(ReviewQueries queries, ReviewModerationService moderation) {
        this.queries = queries;
        this.moderation = moderation;
    }

    @GetMapping
    PagedModel<StaffReviewView> list(@RequestParam(required = false) String status,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(queries.findForStaff(status, ReviewPages.newestFirst(page, size)));
    }

    @PutMapping("/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hide(@PathVariable UUID id, @RequestBody @Valid ModerationRequest request) {
        moderation.hide(id, CurrentUser.get().id(), request.reason());
    }

    @PutMapping("/{id}/show")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void show(@PathVariable UUID id, @RequestBody @Valid ModerationRequest request) {
        moderation.show(id, CurrentUser.get().id(), request.reason());
    }
}
