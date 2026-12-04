package com.bookstore.identity.application;

import com.bookstore.identity.AccountQueryPort;
import com.bookstore.identity.ShipperSnapshot;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt cổng công khai AccountQueryPort cho ordering. */
@Service
public class AccountQueryService implements AccountQueryPort {
    private final AccountRepository accounts;

    public AccountQueryService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveShipper(UUID accountId) {
        return accountId != null && accounts.findById(accountId)
                .filter(a -> a.role() == Role.SHIPPER && a.isActive())
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShipperSnapshot> listShippers() {
        return accounts.findByRoleAndStatus(Role.SHIPPER, AccountStatus.ACTIVE).stream()
                .map(a -> new ShipperSnapshot(a.id(), a.email()))
                .toList();
    }
}
