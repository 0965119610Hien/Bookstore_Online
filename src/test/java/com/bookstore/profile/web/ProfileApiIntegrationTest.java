package com.bookstore.profile.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.profile.AddressQueryPort;
import com.bookstore.testsupport.IntegrationTestBase;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ProfileApiIntegrationTest extends IntegrationTestBase {

    @Autowired AddressQueryPort addressPort;

    /** Đăng ký qua API, đăng nhập, đợi listener tạo hồ sơ. Trả {accountId, accessToken}. */
    private String[] newCustomer(String fullName) throws Exception {
        var email = uniqueEmail("kh");
        var id = bodyOf(postJson("/api/auth/register", null,
                Map.of("email", email, "password", PASSWORD, "fullName", fullName)).andExpect(status().isCreated()))
                .get("id").asText();
        var token = login(email, PASSWORD).get("accessToken").asText();
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> getJson("/api/profile", token).andExpect(status().isOk()));
        return new String[]{id, token};
    }

    private static Map<String, Object> address(String name, boolean isDefault) {
        var m = new HashMap<String, Object>();
        m.put("receiverName", name);
        m.put("receiverPhone", "0901234567");
        m.put("province", "Đà Nẵng");
        m.put("district", "Hải Châu");
        m.put("ward", "Thạch Thang");
        m.put("street", "1 Lê Lợi");
        m.put("isDefault", isDefault);
        return m;
    }

    private long defaultCount(String accountId) {
        return jdbc.queryForObject("""
                select count(*) from profile.addresses a join profile.user_profiles p on p.id = a.profile_id
                where p.account_id = cast(? as uuid) and a.is_default""", Long.class, accountId);
    }

    @Test
    void registrationCreatesAProfileWithTheRegisteredNameThroughTheEvent() throws Exception {
        var customer = newCustomer("Nguyễn Văn An");

        getJson("/api/profile", customer[1])
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(customer[0]))
                .andExpect(jsonPath("$.fullName").value("Nguyễn Văn An"))
                .andExpect(jsonPath("$.addresses.length()").value(0));
    }

    @Test
    void theEventPublicationIsRecordedAsCompleted() throws Exception {
        var customer = newCustomer("Lê Bình");

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            var open = jdbc.queryForObject("""
                    select count(*) from public.event_publication
                    where serialized_event like ? and completion_date is null""", Long.class, "%" + customer[0] + "%");
            var done = jdbc.queryForObject("""
                    select count(*) from public.event_publication
                    where serialized_event like ? and completion_date is not null""", Long.class, "%" + customer[0] + "%");
            assertThat(open).isZero();
            assertThat(done).isEqualTo(1);
        });
    }

    @Test
    void profileEndpointsRequireLogin() throws Exception {
        getJson("/api/profile", null).andExpect(status().isUnauthorized());
        putJson("/api/profile", null, Map.of("fullName", "A")).andExpect(status().isUnauthorized());
        postJson("/api/profile/addresses", null, address("Nhà", false)).andExpect(status().isUnauthorized());
        deleteJson("/api/profile/addresses/" + UUID.randomUUID(), null).andExpect(status().isUnauthorized());
    }

    @Test
    void everyRoleHasItsOwnProfile() throws Exception {
        for (var role : new String[]{"SALES_STAFF", "SHIPPER", "ADMIN"}) {
            var email = uniqueEmail(role.toLowerCase());
            var id = createAccount(email, role);
            var token = login(email, PASSWORD).get("accessToken").asText();
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                    getJson("/api/profile", token).andExpect(status().isOk()).andExpect(jsonPath("$.accountId").value(id.toString())));
        }
    }

    @Test
    void updateProfilePersistsAndValidates() throws Exception {
        var token = newCustomer("Trần Cường")[1];

        putJson("/api/profile", token, Map.of("fullName", "Trần Văn Cường", "phone", "0912 345 678",
                "birthday", "1999-12-31", "avatarUrl", "https://img.example/c.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Trần Văn Cường"));

        getJson("/api/profile", token)
                .andExpect(jsonPath("$.phone").value("0912 345 678"))
                .andExpect(jsonPath("$.birthday").value("1999-12-31"))
                .andExpect(jsonPath("$.avatarUrl").value("https://img.example/c.png"));

        putJson("/api/profile", token, Map.of("fullName", "A", "phone", "abc"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.phone").exists());
        putJson("/api/profile", token, Map.of("fullName", "A", "birthday", "2999-01-01"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.birthday").exists());
        putJson("/api/profile", token, Map.of("fullName", " "))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.fullName").exists());
        getJson("/api/profile", token).andExpect(jsonPath("$.fullName").value("Trần Văn Cường"));
    }

    @Test
    void firstAddressBecomesDefaultAndIsExposedAsIsDefault() throws Exception {
        var customer = newCustomer("Phạm Dũng");

        postJson("/api/profile/addresses", customer[1], address("Nhà", false))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.isDefault").value(true));
        postJson("/api/profile/addresses", customer[1], address("Công ty", false))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(false));

        getJson("/api/profile", customer[1])
                .andExpect(jsonPath("$.addresses.length()").value(2))
                .andExpect(jsonPath("$.addresses[0].receiverName").value("Nhà"))
                .andExpect(jsonPath("$.addresses[0].isDefault").value(true))
                .andExpect(jsonPath("$.addresses[1].isDefault").value(false));
        assertThat(defaultCount(customer[0])).isEqualTo(1);
    }

    @Test
    void addingAnAddressAsDefaultAndSwitchingDefaultNeverLeavesTwoDefaults() throws Exception {
        var customer = newCustomer("Hồ Em");
        var home = bodyOf(postJson("/api/profile/addresses", customer[1], address("Nhà", false)).andExpect(status().isCreated())).get("id").asText();
        var work = bodyOf(postJson("/api/profile/addresses", customer[1], address("Công ty", true)).andExpect(status().isCreated()))
                .get("id").asText();
        assertThat(defaultCount(customer[0])).isEqualTo(1);
        getJson("/api/profile", customer[1]).andExpect(jsonPath("$.addresses[0].id").value(work));

        putJson("/api/profile/addresses/" + home + "/default", customer[1], null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addresses[0].id").value(home))
                .andExpect(jsonPath("$.addresses[0].isDefault").value(true))
                .andExpect(jsonPath("$.addresses[1].isDefault").value(false));
        assertThat(defaultCount(customer[0])).isEqualTo(1);

        putJson("/api/profile/addresses/" + work + "/default", customer[1], null).andExpect(status().isOk());
        assertThat(defaultCount(customer[0])).isEqualTo(1);
    }

    @Test
    void updatingProfileOrAnAddressKeepsTheDefaultFlag() throws Exception {
        var customer = newCustomer("Đinh Phúc");
        var id = bodyOf(postJson("/api/profile/addresses", customer[1], address("Nhà", false)).andExpect(status().isCreated())).get("id").asText();

        putJson("/api/profile", customer[1], Map.of("fullName", "Đinh Văn Phúc")).andExpect(status().isOk());
        assertThat(defaultCount(customer[0])).isEqualTo(1);

        putJson("/api/profile/addresses/" + id, customer[1], address("Nhà mới", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addresses[0].receiverName").value("Nhà mới"))
                .andExpect(jsonPath("$.addresses[0].isDefault").value(true));
        assertThat(defaultCount(customer[0])).isEqualTo(1);
    }

    @Test
    void deletingTheDefaultPromotesAnotherAndDeletingTheLastEmptiesTheBook() throws Exception {
        var customer = newCustomer("Giang Hà");
        var home = bodyOf(postJson("/api/profile/addresses", customer[1], address("Nhà", false)).andExpect(status().isCreated())).get("id").asText();
        var work = bodyOf(postJson("/api/profile/addresses", customer[1], address("Công ty", false)).andExpect(status().isCreated()))
                .get("id").asText();

        deleteJson("/api/profile/addresses/" + home, customer[1]).andExpect(status().isNoContent());
        getJson("/api/profile", customer[1])
                .andExpect(jsonPath("$.addresses.length()").value(1))
                .andExpect(jsonPath("$.addresses[0].id").value(work))
                .andExpect(jsonPath("$.addresses[0].isDefault").value(true));
        assertThat(defaultCount(customer[0])).isEqualTo(1);

        deleteJson("/api/profile/addresses/" + work, customer[1]).andExpect(status().isNoContent());
        getJson("/api/profile", customer[1]).andExpect(jsonPath("$.addresses.length()").value(0));
        assertThat(defaultCount(customer[0])).isZero();
    }

    @Test
    void addressInputIsValidated() throws Exception {
        var token = newCustomer("Kiều Lan")[1];
        var bad = address(" ", false);
        bad.put("receiverPhone", "abc");
        bad.put("street", "");

        postJson("/api/profile/addresses", token, bad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.receiverName").exists())
                .andExpect(jsonPath("$.errors.receiverPhone").exists())
                .andExpect(jsonPath("$.errors.street").exists());
        getJson("/api/profile", token).andExpect(jsonPath("$.addresses.length()").value(0));
    }

    @Test
    void addressBookIsLimitedToTen() throws Exception {
        var token = newCustomer("Mai Nam")[1];
        for (int i = 0; i < 10; i++) {
            postJson("/api/profile/addresses", token, address("Địa chỉ " + i, false)).andExpect(status().isCreated());
        }

        postJson("/api/profile/addresses", token, address("Thừa", false))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ADDRESS_LIMIT_REACHED"));
        getJson("/api/profile", token).andExpect(jsonPath("$.addresses.length()").value(10));
    }

    @Test
    void youCannotSeeChangeOrDeleteSomeoneElsesAddress() throws Exception {
        var owner = newCustomer("Chủ Nhà");
        var intruder = newCustomer("Kẻ Lạ");
        var id = bodyOf(postJson("/api/profile/addresses", owner[1], address("Nhà riêng", false)).andExpect(status().isCreated()))
                .get("id").asText();

        putJson("/api/profile/addresses/" + id, intruder[1], address("Bị sửa", false))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ADDRESS_NOT_FOUND"));
        putJson("/api/profile/addresses/" + id + "/default", intruder[1], null).andExpect(status().isNotFound());
        deleteJson("/api/profile/addresses/" + id, intruder[1]).andExpect(status().isNotFound());

        getJson("/api/profile", owner[1])
                .andExpect(jsonPath("$.addresses.length()").value(1))
                .andExpect(jsonPath("$.addresses[0].receiverName").value("Nhà riêng"));
        getJson("/api/profile", intruder[1]).andExpect(jsonPath("$.addresses.length()").value(0));
    }

    @Test
    void addressQueryPortOnlyServesTheOwnerAndSnapshotsTheFields() throws Exception {
        var owner = newCustomer("Chủ Hàng");
        var other = newCustomer("Người Khác");
        var id = UUID.fromString(bodyOf(postJson("/api/profile/addresses", owner[1], address("Nhà", false))
                .andExpect(status().isCreated())).get("id").asText());

        var snapshot = addressPort.findAddress(UUID.fromString(owner[0]), id).orElseThrow();
        assertThat(snapshot.id()).isEqualTo(id);
        assertThat(snapshot.receiverName()).isEqualTo("Nhà");
        assertThat(snapshot.province()).isEqualTo("Đà Nẵng");
        assertThat(snapshot.street()).isEqualTo("1 Lê Lợi");

        assertThat(addressPort.findAddress(UUID.fromString(other[0]), id)).isEmpty();
        assertThat(addressPort.findAddress(UUID.fromString(owner[0]), UUID.randomUUID())).isEmpty();
    }

    @Test
    void anUnknownAddressIdIs404AndAMalformedOneIs400() throws Exception {
        var token = newCustomer("Quang Vinh")[1];
        deleteJson("/api/profile/addresses/" + UUID.randomUUID(), token).andExpect(status().isNotFound());
        deleteJson("/api/profile/addresses/khong-phai-uuid", token).andExpect(status().isBadRequest());
    }
}
