package com.bookstore.catalog.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.testsupport.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CatalogApiIntegrationTest extends IntegrationTestBase {
    @Autowired BookJpaRepository books;

    @Test
    void manages_books_and_hides_them_from_public_queries_but_not_the_real_query_port() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var customer = accessTokenFor("CUSTOMER");
        var slug = token();
        var input = new LinkedHashMap<>(Map.of("isbn", slug, "slug", slug, "title", "Sách kiểm thử", "price", 90_000));
        postJson("/api/staff/books", null, input).andExpect(status().isUnauthorized());
        postJson("/api/staff/books", customer, input).andExpect(status().isForbidden());

        var book = created("/api/staff/books", admin, input);
        var id = book.path("id").asText();
        getJson("/api/books/" + slug, null).andExpect(status().isOk());
        postJson("/api/staff/books", admin, input).andExpect(status().isConflict());

        input.put("title", "Sách đã cập nhật");
        putJson("/api/staff/books/" + id, admin, input).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Sách đã cập nhật"));

        putJson("/api/staff/books/" + id + "/visibility", admin, Map.of("visible", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("HIDDEN"));
        getJson("/api/books/" + slug, null).andExpect(status().isNotFound());
        getJson("/api/books?q=" + slug, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(0));
        getJson("/api/staff/books?q=" + slug + "&status=HIDDEN", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id));

        // Profile test giữ fake cho ordering; truy vấn adapter Catalog trực tiếp trên PostgreSQL.
        var port = new JpaBookQueryPort(books);
        var uuid = UUID.fromString(id);
        assertThat(port.exists(uuid)).isTrue();
        assertThat(port.findByIds(List.of(uuid, UUID.randomUUID()))).hasSize(1)
                .hasEntrySatisfying(uuid, snapshot -> assertThat(snapshot.active()).isFalse());

        putJson("/api/staff/books/" + id + "/visibility", admin, Map.of("visible", true))
                .andExpect(status().isOk());
        getJson("/api/books/" + slug, null).andExpect(status().isOk());
    }

    @Test
    void searches_by_author_isbn_and_category_before_paginating() throws Exception {
        var staff = accessTokenFor("SALES_STAFF");
        var suffix = token();
        var authorId = created("/api/staff/authors", staff, Map.of("name", "Tác giả " + suffix)).path("id").asText();
        var categoryId = created("/api/staff/categories", staff, Map.of("name", "Truyện", "slug", suffix)).path("id").asText();
        var publisherId = created("/api/staff/publishers", staff, Map.of("name", "NXB " + suffix)).path("id").asText();
        var input = new LinkedHashMap<>(Map.of("isbn", suffix, "slug", suffix, "title", "Truyện thứ nhất", "price", 70_000,
                "authorIds", List.of(authorId), "categoryIds", List.of(categoryId), "publisherId", publisherId));
        created("/api/staff/books", staff, input);
        input.put("isbn", suffix + "2");
        input.put("slug", suffix + "2");
        input.put("title", "Truyện thứ hai");
        input.put("price", 80_000);
        var second = created("/api/staff/books", staff, input);

        getJson("/api/books?q=" + suffix + "&categoryId=" + categoryId + "&minPrice=75000&maxPrice=90000", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].publisher.id").value(publisherId));
        getJson("/api/books?q=" + suffix + "2", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(second.path("id").asText()));
        getJson("/api/books?q=" + suffix + "&size=1&page=1", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].authors[0].id").value(authorId));
        getJson("/api/books?minPrice=20&maxPrice=10", null).andExpect(status().isUnprocessableEntity());
        deleteJson("/api/staff/authors/" + authorId, staff).andExpect(status().isConflict());
    }

    @Test
    void edits_and_deletes_unused_references_and_rejects_category_cycles() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var suffix = token();
        var author = created("/api/staff/authors", admin, Map.of("name", "Tác giả")).path("id").asText();
        var publisher = created("/api/staff/publishers", admin, Map.of("name", suffix)).path("id").asText();
        var root = created("/api/staff/categories", admin, Map.of("name", "Cha", "slug", suffix)).path("id").asText();
        var child = created("/api/staff/categories", admin,
                Map.of("name", "Con", "slug", suffix + "-con", "parentId", root)).path("id").asText();

        putJson("/api/staff/authors/" + author, admin, Map.of("name", "Tên mới", "bio", "Tiểu sử"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bio").value("Tiểu sử"));
        putJson("/api/staff/publishers/" + publisher, admin, Map.of("name", suffix + " mới"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(suffix + " mới"));
        putJson("/api/staff/categories/" + child, admin, Map.of("name", "Con mới", "slug", suffix + "-con", "parentId", root))
                .andExpect(status().isOk()).andExpect(jsonPath("$.parentId").value(root));
        putJson("/api/staff/categories/" + root, admin, Map.of("name", "Cha", "slug", suffix, "parentId", child))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CATEGORY_CYCLE"));
        deleteJson("/api/staff/categories/" + root, admin).andExpect(status().isConflict());
        deleteJson("/api/staff/categories/" + child, admin).andExpect(status().isNoContent());
        deleteJson("/api/staff/categories/" + root, admin).andExpect(status().isNoContent());
        deleteJson("/api/staff/authors/" + author, admin).andExpect(status().isNoContent());
        deleteJson("/api/staff/publishers/" + publisher, admin).andExpect(status().isNoContent());
    }

    private JsonNode created(String path, String user, Map<String, ?> input) throws Exception {
        return bodyOf(postJson(path, user, input).andExpect(status().isCreated()));
    }

    private static String token() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
