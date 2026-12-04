package com.bookstore.identity.web;

import com.bookstore.identity.application.AccountAdminService;
import com.bookstore.identity.application.RegisterAccountCommand;
import com.bookstore.identity.application.RegisterAccountUseCase;
import com.bookstore.identity.application.query.AccountQueries;
import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.web.dto.ChangeRoleRequest;
import com.bookstore.identity.web.dto.CreateAccountRequest;
import com.bookstore.identity.web.dto.LockAccountRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Quản trị tài khoản (chỉ Admin). Không có xóa: khóa tài khoản thay cho xóa. */
@RestController
@RequestMapping("/api/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
class AccountAdminController {
    private static final int MAX_PAGE_SIZE = 100;

    private final AccountQueries queries;
    private final RegisterAccountUseCase registerAccount;
    private final AccountAdminService admin;

    AccountAdminController(AccountQueries queries, RegisterAccountUseCase registerAccount, AccountAdminService admin) {
        this.queries = queries;
        this.registerAccount = registerAccount;
        this.admin = admin;
    }

    @GetMapping
    PagedModel<AccountView> list(@RequestParam(required = false) String role,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(name = "q", required = false) String keyword,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return new PagedModel<>(queries.search(role, status, keyword, pageable));
    }

    @GetMapping("/{id}")
    AccountView get(@PathVariable UUID id) {
        return admin.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountView create(@Valid @RequestBody CreateAccountRequest req) {
        return registerAccount.handle(new RegisterAccountCommand(
                req.email(), req.password(), req.fullName(), req.role(), CurrentUser.get().id()));
    }

    @PostMapping("/{id}/lock")
    AccountView lock(@PathVariable UUID id, @Valid @RequestBody(required = false) LockAccountRequest req) {
        return admin.lock(CurrentUser.get().id(), id, req == null ? null : req.reason());
    }

    @PostMapping("/{id}/unlock")
    AccountView unlock(@PathVariable UUID id) {
        return admin.unlock(CurrentUser.get().id(), id);
    }

    @PutMapping("/{id}/role")
    AccountView changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest req) {
        return admin.changeRole(CurrentUser.get().id(), id, req.role());
    }
}
