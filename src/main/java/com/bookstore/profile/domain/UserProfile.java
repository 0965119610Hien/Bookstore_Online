package com.bookstore.profile.domain;

import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hồ sơ người dùng và sổ địa chỉ (địa chỉ là một phần của aggregate này).
 * Bất biến: tối đa 10 địa chỉ; có địa chỉ thì có đúng một địa chỉ mặc định.
 */
public class UserProfile extends AggregateRoot {
    public static final int MAX_ADDRESSES = 10;
    private static final int FULL_NAME_MAX = 150;
    private static final int PHONE_MAX = 20;
    private static final int AVATAR_MAX = 500;

    private final UUID id;
    private final UUID accountId;
    private String fullName;
    private String phone;
    private LocalDate birthday;
    private String avatarUrl;
    private final List<Address> addresses;
    private final Instant createdAt;
    private Instant updatedAt;
    private final Integer version;

    private UserProfile(UUID id, UUID accountId, String fullName, String phone, LocalDate birthday, String avatarUrl,
                        List<Address> addresses, Instant createdAt, Instant updatedAt, Integer version) {
        this.id = id;
        this.accountId = accountId;
        this.fullName = fullName;
        this.phone = phone;
        this.birthday = birthday;
        this.avatarUrl = avatarUrl;
        this.addresses = new ArrayList<>(addresses);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static UserProfile create(UUID id, UUID accountId, String fullName, Instant now) {
        return new UserProfile(id, accountId, checkFullName(fullName), null, null, null, List.of(), now, now, null);
    }

    /** Chỉ mapper gọi. */
    public static UserProfile restore(UUID id, UUID accountId, String fullName, String phone, LocalDate birthday,
                                      String avatarUrl, List<Address> addresses, Instant createdAt, Instant updatedAt,
                                      Integer version) {
        return new UserProfile(id, accountId, fullName, phone, birthday, avatarUrl, addresses, createdAt, updatedAt, version);
    }

    public void updateInfo(String fullName, String phone, LocalDate birthday, String avatarUrl, Instant now) {
        // Kiểm tra hết rồi mới gán, để lỗi không làm aggregate bị sửa dở.
        var newName = checkFullName(fullName);
        var newPhone = blankToNull(phone, PHONE_MAX, "PROFILE_PHONE_INVALID", "Số điện thoại");
        var newAvatar = blankToNull(avatarUrl, AVATAR_MAX, "PROFILE_AVATAR_INVALID", "Đường dẫn ảnh đại diện");
        if (birthday != null && birthday.isAfter(LocalDate.ofInstant(now, java.time.ZoneOffset.UTC))) {
            throw new DomainException("PROFILE_BIRTHDAY_INVALID", "Ngày sinh không được ở tương lai");
        }
        this.fullName = newName;
        this.phone = newPhone;
        this.avatarUrl = newAvatar;
        this.birthday = birthday;
        this.updatedAt = now;
    }

    /** Địa chỉ đầu tiên luôn là mặc định; địa chỉ sau chỉ thành mặc định khi `makeDefault`. */
    public Address addAddress(UUID addressId, String receiverName, String receiverPhone, String province,
                              String district, String ward, String street, boolean makeDefault, Instant now) {
        if (addresses.size() >= MAX_ADDRESSES) {
            throw new DomainException("ADDRESS_LIMIT_REACHED", "Sổ địa chỉ tối đa " + MAX_ADDRESSES + " địa chỉ");
        }
        boolean isDefault = makeDefault || addresses.isEmpty();
        if (isDefault) {
            clearDefault();
        }
        var address = new Address(addressId, receiverName, receiverPhone, province, district, ward, street, isDefault);
        addresses.add(address);
        updatedAt = now;
        return address;
    }

    public void updateAddress(UUID addressId, String receiverName, String receiverPhone, String province,
                              String district, String ward, String street, Instant now) {
        int index = indexOf(addressId);
        addresses.set(index, addresses.get(index).withDetails(receiverName, receiverPhone, province, district, ward, street));
        updatedAt = now;
    }

    public void setDefaultAddress(UUID addressId, Instant now) {
        int index = indexOf(addressId);
        clearDefault();
        addresses.set(index, addresses.get(index).withDefault(true));
        updatedAt = now;
    }

    /** Xóa địa chỉ mặc định mà còn địa chỉ khác thì địa chỉ đầu tiên còn lại trở thành mặc định. */
    public void removeAddress(UUID addressId, Instant now) {
        int index = indexOf(addressId);
        boolean wasDefault = addresses.get(index).isDefault();
        addresses.remove(index);
        if (wasDefault && !addresses.isEmpty()) {
            addresses.set(0, addresses.get(0).withDefault(true));
        }
        updatedAt = now;
    }

    public Optional<Address> findAddress(UUID addressId) {
        return addresses.stream().filter(a -> a.id().equals(addressId)).findFirst();
    }

    private int indexOf(UUID addressId) {
        for (int i = 0; i < addresses.size(); i++) {
            if (addresses.get(i).id().equals(addressId)) {
                return i;
            }
        }
        throw new DomainException("ADDRESS_NOT_FOUND", "Không tìm thấy địa chỉ");
    }

    private void clearDefault() {
        addresses.replaceAll(a -> a.isDefault() ? a.withDefault(false) : a);
    }

    private static String checkFullName(String fullName) {
        if (fullName == null || fullName.isBlank() || fullName.strip().length() > FULL_NAME_MAX) {
            throw new DomainException("PROFILE_FULL_NAME_INVALID", "Họ tên bắt buộc và tối đa " + FULL_NAME_MAX + " ký tự");
        }
        return fullName.strip();
    }

    private static String blankToNull(String value, int max, String code, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.strip().length() > max) {
            throw new DomainException(code, label + " tối đa " + max + " ký tự");
        }
        return value.strip();
    }

    public UUID id() { return id; }
    public UUID accountId() { return accountId; }
    public String fullName() { return fullName; }
    public String phone() { return phone; }
    public LocalDate birthday() { return birthday; }
    public String avatarUrl() { return avatarUrl; }
    public List<Address> addresses() { return Collections.unmodifiableList(addresses); }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Integer version() { return version; }
}
