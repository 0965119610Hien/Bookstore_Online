package com.bookstore.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.identity.application.RegisterAccountCommand;
import com.bookstore.identity.application.RegisterAccountUseCase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Nền cho test tích hợp: Spring Boot đầy đủ + PostgreSQL thật (Testcontainers), Flyway chạy migration thật.
 * Một container dùng chung cho mọi lớp test. Mỗi test dùng email riêng nên không cần dọn dữ liệu.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {
    public static final String PASSWORD = "matkhau123";

    /**
     * Mặc định dùng Testcontainers. Môi trường không chạy được Docker-trong-Docker có thể trỏ tới một PostgreSQL
     * trống bằng biến môi trường TEST_DB_URL (kèm TEST_DB_USER, TEST_DB_PASSWORD); Flyway vẫn migrate từ V0.
     */
    private static final String EXTERNAL_DB_URL = System.getenv("TEST_DB_URL");

    static final PostgreSQLContainer<?> POSTGRES = EXTERNAL_DB_URL == null ? new PostgreSQLContainer<>("postgres:16") : null;

    static {
        if (POSTGRES != null) {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        if (POSTGRES == null) {
            registry.add("spring.datasource.url", () -> EXTERNAL_DB_URL);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DB_USER", "bookstore"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_DB_PASSWORD", "bookstore"));
        } else {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        }
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected RegisterAccountUseCase registerAccount;

    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    // ---------- gọi API ----------

    protected ResultActions send(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    protected ResultActions getJson(String url, String token) throws Exception {
        return send(get(url), token, null);
    }

    protected ResultActions postJson(String url, String token, Object body) throws Exception {
        return send(post(url), token, body);
    }

    protected ResultActions putJson(String url, String token, Object body) throws Exception {
        return send(put(url), token, body);
    }

    protected ResultActions deleteJson(String url, String token) throws Exception {
        return send(delete(url), token, null);
    }

    protected JsonNode bodyOf(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // ---------- dữ liệu mẫu ----------

    /** Tạo tài khoản trực tiếp qua use case (bỏ qua web), trả id. */
    protected UUID createAccount(String email, String role) {
        return registerAccount.handle(new RegisterAccountCommand(email, PASSWORD, "Người dùng " + role, role, null)).id();
    }

    /** Đăng nhập qua API, trả toàn bộ phản hồi (accessToken, refreshToken, account...). */
    protected JsonNode login(String email, String password) throws Exception {
        return bodyOf(postJson("/api/auth/login", null, java.util.Map.of("email", email, "password", password))
                .andExpect(status().isOk()));
    }

    /** Tạo tài khoản role cho trước rồi đăng nhập, trả access token. */
    protected String accessTokenFor(String role) throws Exception {
        var email = uniqueEmail(role.toLowerCase());
        createAccount(email, role);
        return login(email, PASSWORD).get("accessToken").asText();
    }

    /** Sách thật đang bán (catalog) đã nhập {@code stock} cuốn (inventory), tạo qua API của NVBH. Trả id sách. */
    protected UUID createBookInStock(String title, long price, int stock) throws Exception {
        var staff = accessTokenFor("SALES_STAFF");
        var code = UUID.randomUUID().toString().replace("-", "").substring(0, 13);
        var id = UUID.fromString(bodyOf(postJson("/api/staff/books", staff, java.util.Map.of(
                "isbn", code, "slug", "sach-" + code, "title", title, "price", price))
                .andExpect(status().isCreated())).get("id").asText());
        if (stock > 0) {
            postJson("/api/staff/inventory/" + id + "/movements", staff, java.util.Map.of("type", "IMPORT", "quantity", stock))
                    .andExpect(status().isCreated());
        }
        return id;
    }

    /** Ẩn sách (ngừng bán). */
    protected void hideBook(UUID bookId) throws Exception {
        putJson("/api/staff/books/" + bookId + "/visibility", accessTokenFor("SALES_STAFF"), java.util.Map.of("visible", false))
                .andExpect(status().is2xxSuccessful());
    }
}
