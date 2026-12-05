package com.bookstore.catalog.domain;

import java.util.Set;
import java.util.UUID;

public record BookDetails(String isbn, String title, String slug, String description, long price, String coverUrl,
                          UUID publisherId, Short publishYear, Integer pages, Set<UUID> authorIds,
                          Set<UUID> categoryIds) {

    public BookDetails {
        authorIds = immutable(authorIds);
        categoryIds = immutable(categoryIds);
    }

    BookDetails validated() {
        if (price <= 0) {
            throw CatalogText.invalid("Giá bán phải lớn hơn 0");
        }
        if (publishYear != null && publishYear <= 0) {
            throw CatalogText.invalid("Năm xuất bản phải lớn hơn 0");
        }
        if (pages != null && pages <= 0) {
            throw CatalogText.invalid("Số trang phải lớn hơn 0");
        }
        return new BookDetails(CatalogText.required(isbn, 20, "ISBN"), CatalogText.required(title, 255, "Tên sách"),
                CatalogText.slug(slug, 280), CatalogText.optional(description, 20_000, "Mô tả"), price,
                CatalogText.optional(coverUrl, 500, "Địa chỉ ảnh bìa"), publisherId, publishYear, pages,
                authorIds, categoryIds);
    }

    private static Set<UUID> immutable(Set<UUID> ids) {
        if (ids == null) {
            return Set.of();
        }
        if (ids.stream().anyMatch(id -> id == null)) {
            throw CatalogText.invalid("Mã tác giả và danh mục không được để trống");
        }
        return Set.copyOf(ids);
    }
}
