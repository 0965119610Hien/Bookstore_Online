package com.bookstore.ordering.infrastructure.fake;

import com.bookstore.profile.AddressQueryPort;
import com.bookstore.profile.AddressSnapshot;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Mỗi tài khoản có 2 địa chỉ giả, id suy ra từ accountId nên ổn định giữa các lần gọi. */
@Component
@Profile("fake-ports")
class FakeAddressAdapter implements AddressQueryPort {

    @Override
    public Optional<AddressSnapshot> findAddress(UUID accountId, UUID addressId) {
        return listAddresses(accountId).stream().filter(a -> a.id().equals(addressId)).findFirst();
    }

    @Override
    public List<AddressSnapshot> listAddresses(UUID accountId) {
        return List.of(
                new AddressSnapshot(idOf(accountId, "home"), "Nguyễn Văn A", "0905123456",
                        "Đà Nẵng", "Hải Châu", "Hải Châu 1", "12 Lê Duẩn", true),
                new AddressSnapshot(idOf(accountId, "work"), "Nguyễn Văn A", "0905123456",
                        "Đà Nẵng", "Liên Chiểu", "Hòa Khánh Bắc", "54 Nguyễn Lương Bằng", false));
    }

    private static UUID idOf(UUID accountId, String label) {
        return UUID.nameUUIDFromBytes((accountId + "-" + label).getBytes(StandardCharsets.UTF_8));
    }
}
