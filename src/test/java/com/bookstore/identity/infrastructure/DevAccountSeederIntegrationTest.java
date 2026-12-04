package com.bookstore.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.testsupport.IntegrationTestBase;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.context.ActiveProfiles;

/** Profile "dev" tạo 4 tài khoản mẫu; kiểm tra đăng nhập được và chạy lại không tạo trùng. */
@ActiveProfiles("dev")
class DevAccountSeederIntegrationTest extends IntegrationTestBase {

    @Autowired DevAccountSeeder seeder;

    @Test
    void seedsOneAccountPerRoleThatCanLogInAndOwnsAProfile() throws Exception {
        var cases = new String[][]{
                {"admin@bookstore.vn", "Admin@123", "ADMIN"},
                {"sales@bookstore.vn", "Sales@123", "SALES_STAFF"},
                {"shipper@bookstore.vn", "Shipper@123", "SHIPPER"},
                {"customer@bookstore.vn", "Customer@123", "CUSTOMER"},
        };
        for (var c : cases) {
            var session = login(c[0], c[1]);
            assertThat(session.get("account").get("role").asText()).isEqualTo(c[2]);
            var token = session.get("accessToken").asText();
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                    getJson("/api/profile", token).andExpect(status().isOk()).andExpect(jsonPath("$.fullName").exists()));
        }
    }

    @Test
    void runningTheSeederAgainDoesNotCreateDuplicates() {
        seeder.run(new DefaultApplicationArguments());
        seeder.run(new DefaultApplicationArguments());

        var count = jdbc.queryForObject("select count(*) from identity.accounts where email like '%@bookstore.vn'", Long.class);
        assertThat(count).isEqualTo(4);
    }
}
