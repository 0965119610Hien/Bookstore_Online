package com.bookstore.catalog.domain;

import java.util.UUID;

public record Publisher(UUID id, String name, Integer version) {
    public static Publisher create(String name) {
        return new Publisher(UUID.randomUUID(), CatalogText.required(name, 150, "Tên nhà xuất bản"), null);
    }

    public Publisher rename(String name) {
        return new Publisher(id, CatalogText.required(name, 150, "Tên nhà xuất bản"), version);
    }
}
