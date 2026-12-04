package com.bookstore.identity.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.testsupport.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthApiIntegrationTest extends IntegrationTestBase {

    @Test
    void registerCreatesAnActiveCustomerAndNeverEchoesThePassword() throws Exception {
        var email = uniqueEmail("an");

        var response = postJson("/api/auth/register", null,
                Map.of("email", email.toUpperCase(), "password", PASSWORD, "fullName", "Nguyễn An"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        var stored = jdbc.queryForObject("select password_hash from identity.accounts where email = ?", String.class, email);
        assertThat(stored).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(bodyOf(response).get("id").asText()).isNotBlank();
    }

    @Test
    void registerIgnoresAnAttemptToChooseTheRole() throws Exception {
        var email = uniqueEmail("sneaky");

        postJson("/api/auth/register", null,
                Map.of("email", email, "password", PASSWORD, "fullName", "Kẻ gian", "role", "ADMIN"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void registerRejectsDuplicateEmailIgnoringCase() throws Exception {
        var email = uniqueEmail("dup");
        postJson("/api/auth/register", null, Map.of("email", email, "password", PASSWORD, "fullName", "A")).andExpect(status().isCreated());

        postJson("/api/auth/register", null, Map.of("email", email.toUpperCase(), "password", PASSWORD, "fullName", "B"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ACCOUNT_EMAIL_TAKEN"));
    }

    @Test
    void registerValidatesFieldsAndReportsThemPerField() throws Exception {
        postJson("/api/auth/register", null, Map.of("email", "khong-phai-email", "password", "123", "fullName", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.fullName").exists());
    }

    @Test
    void registerEnforcesThePasswordPolicy() throws Exception {
        postJson("/api/auth/register", null, Map.of("email", uniqueEmail("weak"), "password", "chuachucai", "fullName", "A"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PASSWORD_WEAK"));
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType("application/json").content("{khong phai json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void loginWithWrongPasswordAndWithUnknownEmailGiveIdenticalResponses() throws Exception {
        var email = uniqueEmail("an");
        createAccount(email, "CUSTOMER");

        var wrongPassword = postJson("/api/auth/login", null, Map.of("email", email, "password", "sai-mat-khau1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));
        var unknownEmail = postJson("/api/auth/login", null, Map.of("email", uniqueEmail("ghost"), "password", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));

        assertThat(bodyOf(wrongPassword).get("detail")).isEqualTo(bodyOf(unknownEmail).get("detail"));
    }

    @Test
    void loginReturnsTokensAndMeIdentifiesTheCaller() throws Exception {
        var email = uniqueEmail("an");
        var id = createAccount(email, "CUSTOMER");

        var session = login(email.toUpperCase(), PASSWORD);

        assertThat(session.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(session.get("expiresInSeconds").asLong()).isEqualTo(900);
        assertThat(session.get("refreshToken").asText()).isNotBlank();
        getJson("/api/auth/me", session.get("accessToken").asText())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void refreshTokenIsStoredOnlyAsAHash() throws Exception {
        var email = uniqueEmail("an");
        createAccount(email, "CUSTOMER");

        var refresh = login(email, PASSWORD).get("refreshToken").asText();

        var hashes = jdbc.queryForList("""
                select t.token_hash from identity.refresh_tokens t
                join identity.accounts a on a.id = t.account_id where a.email = ?""", String.class, email);
        assertThat(hashes).hasSize(1).doesNotContain(refresh);
        assertThat(hashes.get(0)).hasSize(64);
    }

    @Test
    void protectedEndpointsRejectMissingMalformedAndForgedTokensWithJson401() throws Exception {
        getJson("/api/auth/me", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_UNAUTHENTICATED"));
        getJson("/api/auth/me", "rac.rac.rac").andExpect(status().isUnauthorized());
        getJson("/api/profile", "rac").andExpect(status().isUnauthorized());
        getJson("/api/admin/accounts", null).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRotatesAndReusingTheOldTokenKillsTheWholeSession() throws Exception {
        var email = uniqueEmail("an");
        createAccount(email, "CUSTOMER");
        var first = login(email, PASSWORD).get("refreshToken").asText();

        var second = bodyOf(postJson("/api/auth/refresh", null, Map.of("refreshToken", first)).andExpect(status().isOk()))
                .get("refreshToken").asText();
        assertThat(second).isNotEqualTo(first);

        postJson("/api/auth/refresh", null, Map.of("refreshToken", first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
        postJson("/api/auth/refresh", null, Map.of("refreshToken", second))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
    }

    @Test
    void refreshWithAnUnknownTokenIs401() throws Exception {
        postJson("/api/auth/refresh", null, Map.of("refreshToken", "token-khong-ton-tai"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
        postJson("/api/auth/refresh", null, Map.of("refreshToken", " ")).andExpect(status().isBadRequest());
    }

    @Test
    void logoutRevokesTheRefreshTokenAndRepeatingItIsHarmless() throws Exception {
        var email = uniqueEmail("an");
        createAccount(email, "CUSTOMER");
        var refresh = login(email, PASSWORD).get("refreshToken").asText();

        postJson("/api/auth/logout", null, Map.of("refreshToken", refresh)).andExpect(status().isNoContent());
        postJson("/api/auth/logout", null, Map.of("refreshToken", refresh)).andExpect(status().isNoContent());

        postJson("/api/auth/refresh", null, Map.of("refreshToken", refresh)).andExpect(status().isUnauthorized());
    }

    @Test
    void rolesAreEnforcedOnAdminEndpoints() throws Exception {
        for (var role : new String[]{"CUSTOMER", "SALES_STAFF", "SHIPPER"}) {
            getJson("/api/admin/accounts", accessTokenFor(role))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
        getJson("/api/admin/accounts", accessTokenFor("ADMIN")).andExpect(status().isOk());
    }

    @Test
    void adminListsAccountsWithPagingFiltersAndKeyword() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var tag = UUID.randomUUID().toString().substring(0, 8);
        createAccount("zz-" + tag + "-a@example.com", "SHIPPER");
        createAccount("zz-" + tag + "-b@example.com", "SHIPPER");
        createAccount("zz-" + tag + "-c@example.com", "CUSTOMER");

        getJson("/api/admin/accounts?q=ZZ-" + tag, admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist());
        getJson("/api/admin/accounts?q=zz-" + tag + "&role=SHIPPER", admin)
                .andExpect(jsonPath("$.page.totalElements").value(2));
        getJson("/api/admin/accounts?q=zz-" + tag + "&role=SHIPPER&size=1&page=1", admin)
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.page.totalPages").value(2));
        getJson("/api/admin/accounts?q=zz-" + tag + "&status=LOCKED", admin)
                .andExpect(jsonPath("$.page.totalElements").value(0));
        getJson("/api/admin/accounts?role=BOSS", admin)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ROLE_INVALID"));
    }

    @Test
    void adminCreatesAStaffAccountThatCanLogInAndGetsAProfile() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var email = uniqueEmail("sales");

        var created = bodyOf(postJson("/api/admin/accounts", admin,
                Map.of("email", email, "password", PASSWORD, "fullName", "Nhân viên Một", "role", "SALES_STAFF"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("SALES_STAFF")));

        var session = login(email, PASSWORD);
        assertThat(session.get("account").get("id").asText()).isEqualTo(created.get("id").asText());
    }

    @Test
    void adminCreateValidatesTheRole() throws Exception {
        var admin = accessTokenFor("ADMIN");
        postJson("/api/admin/accounts", admin,
                Map.of("email", uniqueEmail("x"), "password", PASSWORD, "fullName", "X", "role", "BOSS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").exists());
    }

    @Test
    void lockingAnAccountStopsLoginAndRefreshAndUnlockingRestoresThem() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var email = uniqueEmail("victim");
        var id = createAccount(email, "CUSTOMER");
        var refresh = login(email, PASSWORD).get("refreshToken").asText();

        postJson("/api/admin/accounts/" + id + "/lock", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"));

        postJson("/api/auth/login", null, Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_ACCOUNT_LOCKED"));
        postJson("/api/auth/refresh", null, Map.of("refreshToken", refresh)).andExpect(status().isUnauthorized());

        postJson("/api/admin/accounts/" + id + "/unlock", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        login(email, PASSWORD);
    }

    @Test
    void lockAcceptsAnOptionalReasonThatIsAuditedAndRejectsAnOverlongOne() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var id = createAccount(uniqueEmail("reason"), "CUSTOMER");

        postJson("/api/admin/accounts/" + id + "/lock", admin, Map.of("reason", "x".repeat(501)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.reason").exists());
        postJson("/api/admin/accounts/" + id + "/lock", admin, Map.of("reason", "Spam đơn hàng"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));

        var reason = jdbc.queryForObject(
                "select payload->>'reason' from shared.audit_logs where action = 'ACCOUNT_LOCKED' and entity_id = ?",
                String.class, id.toString());
        assertThat(reason).isEqualTo("Spam đơn hàng");
    }

    @Test
    void anAdminCannotLockOrDemoteThemselves() throws Exception {
        var email = uniqueEmail("boss");
        var id = createAccount(email, "ADMIN");
        var admin = login(email, PASSWORD).get("accessToken").asText();

        postJson("/api/admin/accounts/" + id + "/lock", admin, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SELF_MODIFY"));
        putJson("/api/admin/accounts/" + id + "/role", admin, Map.of("role", "CUSTOMER"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SELF_MODIFY"));
    }

    @Test
    void changingRoleRevokesRefreshTokensAndNewLoginCarriesTheNewRole() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var email = uniqueEmail("promoted");
        var id = createAccount(email, "CUSTOMER");
        var refresh = login(email, PASSWORD).get("refreshToken").asText();

        putJson("/api/admin/accounts/" + id + "/role", admin, Map.of("role", "SALES_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SALES_STAFF"));

        postJson("/api/auth/refresh", null, Map.of("refreshToken", refresh)).andExpect(status().isUnauthorized());
        var relogin = login(email, PASSWORD);
        assertThat(relogin.get("account").get("role").asText()).isEqualTo("SALES_STAFF");
        getJson("/api/admin/accounts", relogin.get("accessToken").asText()).andExpect(status().isForbidden());
    }

    @Test
    void anAccessTokenStopsWorkingAtOnceWhenTheAccountIsLockedOrItsRoleChanges() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var email = uniqueEmail("kicked");
        var id = createAccount(email, "CUSTOMER");
        var oldToken = login(email, PASSWORD).get("accessToken").asText();
        getJson("/api/auth/me", oldToken).andExpect(status().isOk());

        putJson("/api/admin/accounts/" + id + "/role", admin, Map.of("role", "SALES_STAFF")).andExpect(status().isOk());
        getJson("/api/auth/me", oldToken).andExpect(status().isUnauthorized());

        var newToken = login(email, PASSWORD).get("accessToken").asText();
        getJson("/api/auth/me", newToken).andExpect(status().isOk());

        postJson("/api/admin/accounts/" + id + "/lock", admin, Map.of("reason", "Kiểm tra")).andExpect(status().isOk());
        getJson("/api/auth/me", newToken).andExpect(status().isUnauthorized());

        postJson("/api/admin/accounts/" + id + "/unlock", admin, null).andExpect(status().isOk());
        getJson("/api/auth/me", newToken).andExpect(status().isOk());
    }

    @Test
    void unknownAccountIs404AndBadIdIs400() throws Exception {
        var admin = accessTokenFor("ADMIN");
        getJson("/api/admin/accounts/" + UUID.randomUUID(), admin)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        postJson("/api/admin/accounts/" + UUID.randomUUID() + "/lock", admin, null).andExpect(status().isNotFound());
        getJson("/api/admin/accounts/khong-phai-uuid", admin).andExpect(status().isBadRequest());
    }

    @Test
    void standardMvcErrorsKeepTheirOwnStatusInsteadOfBecoming500() throws Exception {
        var admin = accessTokenFor("ADMIN");
        // sai method -> 405; đường dẫn không có -> 404; thiếu thân yêu cầu -> 400
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/auth/me")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isMethodNotAllowed());
        getJson("/api/khong-ton-tai", admin).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType("application/json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sensitiveActionsAreWrittenToTheAuditLog() throws Exception {
        var adminEmail = uniqueEmail("auditor");
        var adminId = createAccount(adminEmail, "ADMIN");
        var admin = login(adminEmail, PASSWORD).get("accessToken").asText();
        var target = createAccount(uniqueEmail("target"), "CUSTOMER");

        postJson("/api/admin/accounts/" + target + "/lock", admin, null).andExpect(status().isOk());
        putJson("/api/admin/accounts/" + target + "/role", admin, Map.of("role", "SHIPPER")).andExpect(status().isOk());

        var actions = jdbc.queryForList(
                "select action from shared.audit_logs where entity = 'Account' and entity_id = ? order by created_at",
                String.class, target.toString());
        assertThat(actions).containsExactly("ACCOUNT_REGISTERED", "ACCOUNT_LOCKED", "ROLE_CHANGED");
        var actor = jdbc.queryForObject(
                "select actor_id::text from shared.audit_logs where action = 'ACCOUNT_LOCKED' and entity_id = ?",
                String.class, target.toString());
        assertThat(actor).isEqualTo(adminId.toString());
        var payload = jdbc.queryForObject(
                "select payload->>'to' from shared.audit_logs where action = 'ROLE_CHANGED' and entity_id = ?",
                String.class, target.toString());
        assertThat(payload).isEqualTo("SHIPPER");
    }

    @Test
    void failedActionsLeaveNoAuditTrail() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var target = createAccount(uniqueEmail("t"), "CUSTOMER");

        putJson("/api/admin/accounts/" + target + "/role", admin, Map.of("role", "CUSTOMER"))
                .andExpect(status().isUnprocessableEntity());

        var count = jdbc.queryForObject("select count(*) from shared.audit_logs where action = 'ROLE_CHANGED' and entity_id = ?",
                Long.class, target.toString());
        assertThat(count).isZero();
    }

    @Test
    void healthAndApiDocsArePublicButUnknownPathsAreNotLeaked() throws Exception {
        getJson("/actuator/health", null).andExpect(status().isOk());
        getJson("/v3/api-docs", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/profile']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/accounts']").exists());
        getJson("/api/khong-ton-tai", null).andExpect(status().isUnauthorized());
    }
}
