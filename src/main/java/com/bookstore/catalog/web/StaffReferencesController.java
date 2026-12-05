package com.bookstore.catalog.web;

import com.bookstore.catalog.application.ReferenceManagement;
import com.bookstore.catalog.application.query.CatalogLookupService;
import com.bookstore.catalog.application.query.ReferenceQueries.AuthorView;
import com.bookstore.catalog.application.query.ReferenceQueries.CategoryView;
import com.bookstore.catalog.application.query.ReferenceQueries.PublisherView;
import com.bookstore.catalog.web.dto.AuthorRequest;
import com.bookstore.catalog.web.dto.CategoryRequest;
import com.bookstore.catalog.web.dto.PublisherRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff")
@PreAuthorize("hasAnyRole('ADMIN', 'SALES_STAFF')")
class StaffReferencesController {
    private final ReferenceManagement management;
    private final CatalogLookupService lookup;

    StaffReferencesController(ReferenceManagement management, CatalogLookupService lookup) {
        this.management = management;
        this.lookup = lookup;
    }

    @GetMapping("/authors/{id}")
    AuthorView author(@PathVariable UUID id) {
        return lookup.getAuthor(id);
    }

    @PostMapping("/authors")
    @ResponseStatus(HttpStatus.CREATED)
    AuthorView createAuthor(@RequestBody @Valid AuthorRequest request) {
        return author(management.createAuthor(request.name(), request.bio()));
    }

    @PutMapping("/authors/{id}")
    AuthorView editAuthor(@PathVariable UUID id, @RequestBody @Valid AuthorRequest request) {
        management.editAuthor(id, request.name(), request.bio());
        return author(id);
    }

    @DeleteMapping("/authors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAuthor(@PathVariable UUID id) {
        management.deleteAuthor(id);
    }

    @GetMapping("/publishers/{id}")
    PublisherView publisher(@PathVariable UUID id) {
        return lookup.getPublisher(id);
    }

    @PostMapping("/publishers")
    @ResponseStatus(HttpStatus.CREATED)
    PublisherView createPublisher(@RequestBody @Valid PublisherRequest request) {
        return publisher(management.createPublisher(request.name()));
    }

    @PutMapping("/publishers/{id}")
    PublisherView editPublisher(@PathVariable UUID id, @RequestBody @Valid PublisherRequest request) {
        management.editPublisher(id, request.name());
        return publisher(id);
    }

    @DeleteMapping("/publishers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePublisher(@PathVariable UUID id) {
        management.deletePublisher(id);
    }

    @GetMapping("/categories/{id}")
    CategoryView category(@PathVariable UUID id) {
        return lookup.getCategory(id);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    CategoryView createCategory(@RequestBody @Valid CategoryRequest request) {
        return category(management.createCategory(request.name(), request.slug(), request.parentId()));
    }

    @PutMapping("/categories/{id}")
    CategoryView editCategory(@PathVariable UUID id, @RequestBody @Valid CategoryRequest request) {
        management.editCategory(id, request.name(), request.slug(), request.parentId());
        return category(id);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteCategory(@PathVariable UUID id) {
        management.deleteCategory(id);
    }
}
