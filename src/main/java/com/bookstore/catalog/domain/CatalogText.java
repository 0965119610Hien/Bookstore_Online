package com.bookstore.catalog.domain;

import com.bookstore.shared.domain.DomainException;

final class CatalogText {
    private CatalogText() {}

    static String required(String value, int max, String field) {
        var normalized = optional(value, max, field);
        if (normalized == null) {
            throw invalid(field + " không được để trống");
        }
        return normalized;
    }

    static String optional(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        var normalized = value.strip();
        if (normalized.length() > max) {
            throw invalid(field + " không được vượt quá " + max + " ký tự");
        }
        return normalized;
    }

    static String slug(String value, int max) {
        var slug = required(value, max, "Slug");
        if (!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
            throw invalid("Slug chỉ gồm chữ thường, số và dấu gạch nối giữa các từ");
        }
        return slug;
    }

    static DomainException invalid(String message) {
        return new DomainException("CATALOG_INVALID", message);
    }
}
