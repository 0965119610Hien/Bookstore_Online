package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.application.query.BookQueries;
import com.bookstore.catalog.application.query.BookSearch;
import com.bookstore.catalog.BookView;
import com.bookstore.catalog.BookView.NamedReference;
import com.bookstore.catalog.domain.BookStatus;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JpaBookQueries implements BookQueries {
    private final BookJpaRepository books;
    private final AuthorJpaRepository authors;
    private final CategoryJpaRepository categories;
    private final PublisherJpaRepository publishers;

    JpaBookQueries(BookJpaRepository books, AuthorJpaRepository authors,
                   CategoryJpaRepository categories, PublisherJpaRepository publishers) {
        this.books = books;
        this.authors = authors;
        this.categories = categories;
        this.publishers = publishers;
    }

    @Override
    public Page<BookView> search(BookSearch search, Pageable pageable) {
        var page = books.findAll(BookSpecifications.matches(search), pageable);
        var lookups = loadReferences(page.getContent());
        return page.map(book -> toView(book, lookups));
    }

    @Override
    public Optional<BookView> findPublicBySlug(String slug) {
        return books.findBySlugAndStatus(slug, BookStatus.ACTIVE).map(this::toView);
    }

    @Override
    public Optional<BookView> findById(UUID id) {
        return books.findById(id).map(this::toView);
    }

    private BookView toView(BookJpaEntity book) {
        return toView(book, loadReferences(List.of(book)));
    }

    private static BookView toView(BookJpaEntity book, References lookups) {
        return new BookView(book.id, book.isbn, book.title, book.slug, book.description, book.price, book.coverUrl,
                book.publisherId == null ? null : lookups.publishers().get(book.publisherId), book.publishYear,
                book.pages, book.status.name(), book.ratingAvg, book.ratingCount, book.createdAt, book.updatedAt,
                ordered(book.authorIds, lookups.authors()), ordered(book.categoryIds, lookups.categories()));
    }

    private References loadReferences(List<BookJpaEntity> page) {
        var authorIds = new HashSet<UUID>();
        var categoryIds = new HashSet<UUID>();
        var publisherIds = new HashSet<UUID>();
        for (var book : page) {
            authorIds.addAll(book.authorIds);
            categoryIds.addAll(book.categoryIds);
            if (book.publisherId != null) {
                publisherIds.add(book.publisherId);
            }
        }
        return new References(
                index(authors.findAllById(authorIds).stream().map(a -> new NamedReference(a.id, a.name)).toList()),
                index(categories.findAllById(categoryIds).stream().map(c -> new NamedReference(c.id, c.name)).toList()),
                index(publishers.findAllById(publisherIds).stream().map(p -> new NamedReference(p.id, p.name)).toList()));
    }

    private static Map<UUID, NamedReference> index(List<NamedReference> entries) {
        return entries.stream().collect(Collectors.toMap(NamedReference::id, Function.identity()));
    }

    private static List<NamedReference> ordered(Collection<UUID> ids, Map<UUID, NamedReference> entries) {
        return ids.stream().map(entries::get).sorted(Comparator.comparing(NamedReference::name)
                .thenComparing(NamedReference::id)).toList();
    }

    private record References(Map<UUID, NamedReference> authors, Map<UUID, NamedReference> categories,
                              Map<UUID, NamedReference> publishers) {}
}
