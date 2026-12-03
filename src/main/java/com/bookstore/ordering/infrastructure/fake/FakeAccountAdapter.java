package com.bookstore.ordering.infrastructure.fake;

import com.bookstore.identity.AccountQueryPort;
import com.bookstore.identity.ShipperSummary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Hai shipper cố định. */
@Component
@Profile("fake-ports")
class FakeAccountAdapter implements AccountQueryPort {
    static final List<ShipperSummary> SHIPPERS = List.of(
            new ShipperSummary(UUID.fromString("00000000-0000-0000-0000-00000000a001"), "Trần Shipper", "shipper1@bookstore.local"),
            new ShipperSummary(UUID.fromString("00000000-0000-0000-0000-00000000a002"), "Lê Giao Hàng", "shipper2@bookstore.local"));

    @Override
    public boolean isActiveShipper(UUID accountId) {
        return SHIPPERS.stream().anyMatch(s -> s.id().equals(accountId));
    }

    @Override
    public List<ShipperSummary> listActiveShippers() {
        return SHIPPERS;
    }
}
