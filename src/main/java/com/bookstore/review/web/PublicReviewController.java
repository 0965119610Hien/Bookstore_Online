package com.bookstore.review.web;

import com.bookstore.review.application.query.PublicReviewView;
import com.bookstore.review.application.query.ReviewQueries;
import java.util.UUID;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PublicReviewController {
    private final ReviewQueries queries;

    PublicReviewController(ReviewQueries queries) {
        this.queries = queries;
    }

    @GetMapping("/api/reviews")
    PagedModel<PublicReviewView> byBook(@RequestParam UUID bookId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(queries.findVisible(bookId, ReviewPages.newestFirst(page, size)));
    }
}
