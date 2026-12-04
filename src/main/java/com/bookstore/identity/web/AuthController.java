package com.bookstore.identity.web;

import com.bookstore.identity.application.AuthFacade;
import com.bookstore.identity.application.AuthSessionView;
import com.bookstore.identity.application.RegisterAccountCommand;
import com.bookstore.identity.application.RegisterAccountUseCase;
import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.web.dto.LoginRequest;
import com.bookstore.identity.web.dto.RefreshRequest;
import com.bookstore.identity.web.dto.RegisterRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final RegisterAccountUseCase registerAccount;
    private final AuthFacade auth;

    AuthController(RegisterAccountUseCase registerAccount, AuthFacade auth) {
        this.registerAccount = registerAccount;
        this.auth = auth;
    }

    /** Khách tự đăng ký: luôn là CUSTOMER, không cho client chọn role. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView register(@Valid @RequestBody RegisterRequest req) {
        return registerAccount.handle(new RegisterAccountCommand(req.email(), req.password(), req.fullName(), "CUSTOMER", null));
    }

    @PostMapping("/login")
    AuthSessionView login(@Valid @RequestBody LoginRequest req,
                          @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return auth.login(req.email(), req.password(), userAgent);
    }

    @PostMapping("/refresh")
    AuthSessionView refresh(@Valid @RequestBody RefreshRequest req,
                            @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return auth.refresh(req.refreshToken(), userAgent);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest req) {
        auth.logout(req.refreshToken());
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    AccountView me() {
        return auth.me(CurrentUser.get().id());
    }
}
