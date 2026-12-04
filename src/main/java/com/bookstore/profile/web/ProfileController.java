package com.bookstore.profile.web;

import com.bookstore.profile.application.AddressCommand;
import com.bookstore.profile.application.AddressView;
import com.bookstore.profile.application.ProfileService;
import com.bookstore.profile.application.ProfileView;
import com.bookstore.profile.application.UpdateProfileCommand;
import com.bookstore.profile.web.dto.AddressRequest;
import com.bookstore.profile.web.dto.UpdateProfileRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Hồ sơ và sổ địa chỉ của người đang đăng nhập (mọi role). Id tài khoản lấy từ JWT, không nhận từ client. */
@RestController
@RequestMapping("/api/profile")
@PreAuthorize("isAuthenticated()")
class ProfileController {
    private final ProfileService profiles;

    ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    ProfileView get() {
        return profiles.get(CurrentUser.get().id());
    }

    @PutMapping
    ProfileView update(@Valid @RequestBody UpdateProfileRequest req) {
        return profiles.update(CurrentUser.get().id(),
                new UpdateProfileCommand(req.fullName(), req.phone(), req.birthday(), req.avatarUrl()));
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    AddressView addAddress(@Valid @RequestBody AddressRequest req) {
        return profiles.addAddress(CurrentUser.get().id(), toCommand(req));
    }

    @PutMapping("/addresses/{id}")
    ProfileView updateAddress(@PathVariable UUID id, @Valid @RequestBody AddressRequest req) {
        return profiles.updateAddress(CurrentUser.get().id(), id, toCommand(req));
    }

    @PutMapping("/addresses/{id}/default")
    ProfileView setDefault(@PathVariable UUID id) {
        return profiles.setDefaultAddress(CurrentUser.get().id(), id);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAddress(@PathVariable UUID id) {
        profiles.deleteAddress(CurrentUser.get().id(), id);
    }

    private static AddressCommand toCommand(AddressRequest r) {
        return new AddressCommand(r.receiverName(), r.receiverPhone(), r.province(), r.district(), r.ward(),
                r.street(), Boolean.TRUE.equals(r.isDefault()));
    }
}
