package com.bookstore.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.shared.domain.DomainException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookTest {
    private static final Instant NOW = Instant.parse("2026-12-05T00:00:00Z");

    @Test
    void creates_an_active_book_and_changes_visibility_without_changing_the_details() {
        var authors = new HashSet<>(Set.of(UUID.randomUUID()));
        var book = Book.create(details(90_000, "de-men", authors), NOW);
        authors.clear();

        assertThat(book.status()).isEqualTo(BookStatus.ACTIVE);
        assertThat(book.details().title()).isEqualTo("Dế Mèn");
        assertThat(book.details().authorIds()).hasSize(1);

        var hidden = book.changeVisibility(BookStatus.HIDDEN, NOW.plusSeconds(1));
        assertThat(hidden.id()).isEqualTo(book.id());
        assertThat(hidden.createdAt()).isEqualTo(NOW);
        assertThat(hidden.updatedAt()).isEqualTo(NOW.plusSeconds(1));
        assertThat(hidden.details()).isSameAs(book.details());
        assertThat(hidden.changeVisibility(BookStatus.HIDDEN, NOW.plusSeconds(2))).isSameAs(hidden);
    }

    @Test
    void rejects_nonpositive_prices_and_invalid_slugs() {
        assertThatThrownBy(() -> Book.create(details(0, "de-men", Set.of()), NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Book.create(details(90_000, "Dế Mèn!", Set.of()), NOW))
                .isInstanceOf(DomainException.class);
    }

    private static BookDetails details(long price, String slug, Set<UUID> authors) {
        return new BookDetails("123", "  Dế Mèn  ", slug, null, price, null, null, null, null, authors, Set.of());
    }
}
