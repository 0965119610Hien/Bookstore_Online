package com.bookstore.catalog.domain;

import java.util.UUID;

public record Category(UUID id, String name, String slug, UUID parentId, Integer version) {
    public static Category create(String name, String slug, UUID parentId) {
        return new Category(UUID.randomUUID(), CatalogText.required(name, 100, "Tên danh mục"),
                CatalogText.slug(slug, 120), parentId, null);
    }

    public Category edit(String name, String slug, UUID parentId) {
        if (id.equals(parentId)) {
            throw CatalogText.invalid("Danh mục không thể là cha của chính nó");
        }
        return new Category(id, CatalogText.required(name, 100, "Tên danh mục"),
                CatalogText.slug(slug, 120), parentId, version);
    }
}
