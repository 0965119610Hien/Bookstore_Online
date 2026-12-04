package com.bookstore.identity.application;

import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.Role;
import com.bookstore.shared.application.AuditLogger;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tạo tài khoản: dùng cho khách tự đăng ký và cho Admin tạo tài khoản nhân viên/shipper. */
@Service
public class RegisterAccountUseCase {
    private final AccountRepository accounts;
    private final PasswordHasher hasher;
    private final ApplicationEventPublisher events;
    private final AuditLogger audit;
    private final Clock clock;

    public RegisterAccountUseCase(AccountRepository accounts, PasswordHasher hasher,
                                  ApplicationEventPublisher events, AuditLogger audit, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public AccountView handle(RegisterAccountCommand cmd) {
        PasswordPolicy.check(cmd.password());
        var role = Role.parse(cmd.role());
        var email = Account.normalizeEmail(cmd.email());
        if (accounts.existsByEmail(email)) {
            throw new DomainException("ACCOUNT_EMAIL_TAKEN", "Email đã được sử dụng");
        }
        var account = Account.register(accounts.nextId(), email, hasher.hash(cmd.password()), role,
                cmd.fullName(), clock.instant());
        accounts.save(account);
        account.pullEvents().forEach(events::publishEvent);
        audit.log(cmd.actorId(), cmd.actorId() == null ? "ACCOUNT_REGISTERED" : "ACCOUNT_CREATED",
                "Account", account.id().toString(), Map.of("email", email, "role", role.name()));
        return AccountView.from(account);
    }
}
