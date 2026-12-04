package com.bookstore.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookstore.testsupport.IntegrationTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Kiểm tra cổng công khai AccountQueryPort chạy trên DB thật, đúng như ordering sẽ gọi. */
class AccountQueryPortIntegrationTest extends IntegrationTestBase {

    @Autowired AccountQueryPort port;

    @Test
    void shipperIsListedAndQualifiesWhileActive() {
        var email = uniqueEmail("ship");
        var id = createAccount(email, "SHIPPER");

        assertThat(port.isActiveShipper(id)).isTrue();
        assertThat(port.listShippers()).contains(new ShipperSnapshot(id, email));
    }

    @Test
    void nonShippersAndUnknownIdsDoNotQualify() {
        assertThat(port.isActiveShipper(createAccount(uniqueEmail("c"), "CUSTOMER"))).isFalse();
        assertThat(port.isActiveShipper(createAccount(uniqueEmail("s"), "SALES_STAFF"))).isFalse();
        assertThat(port.isActiveShipper(UUID.randomUUID())).isFalse();
    }

    @Test
    void lockedShipperDisappearsFromTheListAndNoLongerQualifies() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var email = uniqueEmail("ship");
        var id = createAccount(email, "SHIPPER");

        postJson("/api/admin/accounts/" + id + "/lock", admin, null).andExpect(status().isOk());

        assertThat(port.isActiveShipper(id)).isFalse();
        assertThat(port.listShippers()).doesNotContain(new ShipperSnapshot(id, email));

        postJson("/api/admin/accounts/" + id + "/unlock", admin, null).andExpect(status().isOk());
        assertThat(port.isActiveShipper(id)).isTrue();
    }

    @Test
    void roleChangeMovesAnAccountInAndOutOfTheShipperList() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var id = createAccount(uniqueEmail("x"), "CUSTOMER");
        assertThat(port.isActiveShipper(id)).isFalse();

        putJson("/api/admin/accounts/" + id + "/role", admin, Map.of("role", "SHIPPER")).andExpect(status().isOk());
        assertThat(port.isActiveShipper(id)).isTrue();

        putJson("/api/admin/accounts/" + id + "/role", admin, Map.of("role", "CUSTOMER")).andExpect(status().isOk());
        assertThat(port.isActiveShipper(id)).isFalse();
    }
}
