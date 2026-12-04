package com.bookstore.profile.application;

import com.bookstore.identity.AccountRegistered;
import com.bookstore.profile.domain.ProfileRepository;
import com.bookstore.profile.domain.UserProfile;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Nghe AccountRegistered của identity để tạo hồ sơ. Chạy sau commit, giao dịch riêng, và an toàn khi sự kiện được phát lại. */
@Component
public class CreateProfileOnAccountRegistered {
    private final ProfileRepository profiles;

    public CreateProfileOnAccountRegistered(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    @ApplicationModuleListener
    public void on(AccountRegistered event) {
        if (profiles.findByAccountId(event.accountId()).isPresent()) {
            return;
        }
        profiles.save(UserProfile.create(profiles.nextId(), event.accountId(), event.fullName(), event.occurredAt()));
    }
}
