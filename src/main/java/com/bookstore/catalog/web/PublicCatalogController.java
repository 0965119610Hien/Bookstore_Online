package com.bookstore.catalog.web;

import com.bookstore.catalog.application.query.ReferenceQueries;
import com.bookstore.catalog.application.query.ReferenceQueries.AuthorView;
import com.bookstore.catalog.application.query.ReferenceQueries.CategoryView;
import com.bookstore.catalog.application.query.ReferenceQueries.PublisherView;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class PublicCatalogController {
    private final ReferenceQueries references;

    PublicCatalogController(ReferenceQueries references) {
        this.references = references;
    }

    @GetMapping("/authors")
    List<AuthorView> authors() {
        return references.authors();
    }

    @GetMapping("/publishers")
    List<PublisherView> publishers() {
        return references.publishers();
    }

    @GetMapping("/categories")
    List<CategoryView> categories() {
        return references.categories();
    }
}
