package com.bookstore.inventory.web;

import com.bookstore.catalog.PublicBookQueryPort.Filter;
import com.bookstore.inventory.application.PublicBookAvailability;
import com.bookstore.inventory.web.dto.PublicBookResponse;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/books")
class PublicBooksController {
    private final PublicBookAvailability books;

    PublicBooksController(PublicBookAvailability books) {
        this.books = books;
    }

    @GetMapping
    PagedModel<PublicBookResponse> books(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) UUID categoryId,
                                       @RequestParam(required = false) Long minPrice,
                                       @RequestParam(required = false) Long maxPrice,
                                       @RequestParam(defaultValue = "false") boolean inStock,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "12") int size) {
        var sort = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50), sort);
        return new PagedModel<>(books.search(new Filter(q, categoryId, minPrice, maxPrice), inStock, pageable)
                .map(book -> new PublicBookResponse(book.book(), book.availableQuantity())));
    }

    @GetMapping("/{slug}")
    PublicBookResponse book(@PathVariable String slug) {
        var book = books.bySlug(slug);
        return new PublicBookResponse(book.book(), book.availableQuantity());
    }
}
