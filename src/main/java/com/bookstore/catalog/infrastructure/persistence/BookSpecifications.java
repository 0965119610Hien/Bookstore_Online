package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.application.query.BookSearch;
import com.bookstore.catalog.domain.BookStatus;
import com.bookstore.shared.domain.DomainException;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.SetJoin;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

final class BookSpecifications {
    private BookSpecifications() {}

    static Specification<BookJpaEntity> matches(BookSearch search) {
        var status = parseStatus(search.status());
        return (book, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            if (search.eligibleBookIds() != null) {
                conditions.add(search.eligibleBookIds().isEmpty()
                        ? cb.disjunction()
                        : ((HibernateCriteriaBuilder) cb).arrayContains(
                                search.eligibleBookIds().toArray(UUID[]::new), book.<UUID>get("id")));
            }
            if (status != null) {
                conditions.add(cb.equal(book.get("status"), status));
            }
            if (search.categoryId() != null) {
                conditions.add(cb.isMember(search.categoryId(), book.<Set<UUID>>get("categoryIds")));
            }
            if (search.minPrice() != null) {
                conditions.add(cb.ge(book.get("price"), search.minPrice()));
            }
            if (search.maxPrice() != null) {
                conditions.add(cb.le(book.get("price"), search.maxPrice()));
            }
            if (search.keyword() != null && !search.keyword().isBlank()) {
                conditions.add(keyword(book, query, cb, search.keyword()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static Predicate keyword(Root<BookJpaEntity> book, CriteriaQuery<?> query, CriteriaBuilder cb, String keyword) {
        String pattern = "%" + keyword.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var byAuthor = query.subquery(Integer.class);
        var currentBook = byAuthor.correlate(book);
        SetJoin<BookJpaEntity, UUID> authorId = currentBook.joinSet("authorIds");
        var author = byAuthor.from(AuthorJpaEntity.class);
        byAuthor.select(cb.literal(1)).where(cb.equal(author.get("id"), authorId),
                cb.like(cb.lower(author.get("name")), pattern, '!'));

        return cb.or(cb.like(cb.lower(book.get("title")), pattern, '!'),
                cb.like(cb.lower(book.get("isbn")), pattern, '!'), cb.exists(byAuthor));
    }

    private static BookStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return BookStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("BOOK_STATUS_INVALID", "Trạng thái sách không hợp lệ");
        }
    }
}
