package com.bookstore.catalog.domain;

import java.util.UUID;

public record Author(UUID id, String name, String bio, Integer version) {
    public static Author create(String name, String bio) {
        return new Author(UUID.randomUUID(), CatalogText.required(name, 150, "Tên tác giả"),
                CatalogText.optional(bio, 20_000, "Tiểu sử"), null);
    }

    public Author edit(String name, String bio) {
        return new Author(id, CatalogText.required(name, 150, "Tên tác giả"),
                CatalogText.optional(bio, 20_000, "Tiểu sử"), version);
    }
}
