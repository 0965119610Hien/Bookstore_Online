package com.bookstore.catalog.web.dto;

import com.bookstore.catalog.application.BookCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

public record BookRequest(
        @NotBlank @Size(max = 20) String isbn,
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 280) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") String slug,
        @Size(max = 20_000) String description,
        @NotNull @Positive Long price,
        @Size(max = 500) String coverUrl,
        UUID publisherId,
        @Positive Short publishYear,
        @Positive Integer pages,
        Set<@NotNull UUID> authorIds,
        Set<@NotNull UUID> categoryIds) {

    public BookCommand toCommand() {
        return new BookCommand(isbn, title, slug, description, price, coverUrl, publisherId, publishYear,
                pages, authorIds, categoryIds);
    }
}
