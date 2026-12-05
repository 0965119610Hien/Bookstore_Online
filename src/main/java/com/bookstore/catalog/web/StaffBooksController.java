package com.bookstore.catalog.web;

import com.bookstore.catalog.application.BookManagement;
import com.bookstore.catalog.application.query.BookQueries;
import com.bookstore.catalog.application.query.BookSearch;
import com.bookstore.catalog.BookView;
import com.bookstore.catalog.application.query.CatalogLookupService;
import com.bookstore.catalog.web.dto.BookRequest;
import com.bookstore.catalog.web.dto.BookVisibilityRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/books")
@PreAuthorize("hasAnyRole('ADMIN', 'SALES_STAFF')")
class StaffBooksController {
    private final BookQueries books;
    private final BookManagement management;
    private final CatalogLookupService lookup;

    StaffBooksController(BookQueries books, BookManagement management, CatalogLookupService lookup) {
        this.books = books;
        this.management = management;
        this.lookup = lookup;
    }

    @GetMapping
    PagedModel<BookView> books(@RequestParam(required = false) String q,
                               @RequestParam(required = false) String status,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(books.search(new BookSearch(q, null, null, null, status),
                CatalogPages.newestFirst(page, size)));
    }

    @GetMapping("/{id}")
    BookView book(@PathVariable UUID id) {
        return lookup.getBook(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BookView create(@RequestBody @Valid BookRequest request) {
        return book(management.create(request.toCommand()));
    }

    @PutMapping("/{id}")
    BookView edit(@PathVariable UUID id, @RequestBody @Valid BookRequest request) {
        management.edit(id, request.toCommand());
        return book(id);
    }

    @PutMapping("/{id}/visibility")
    BookView visibility(@PathVariable UUID id, @RequestBody @Valid BookVisibilityRequest request) {
        management.changeVisibility(id, request.visible());
        return book(id);
    }
}
