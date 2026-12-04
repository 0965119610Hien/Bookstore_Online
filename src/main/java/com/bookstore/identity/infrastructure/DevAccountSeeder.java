package com.bookstore.identity.infrastructure;

import com.bookstore.identity.application.RegisterAccountCommand;
import com.bookstore.identity.application.RegisterAccountUseCase;
import com.bookstore.identity.domain.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Tạo sẵn 4 tài khoản mẫu (mỗi role một tài khoản) khi chạy profile "dev" để demo. Chạy lại không tạo trùng.
 * Mật khẩu chỉ dành cho môi trường phát triển.
 */
@Component
@Profile("dev")
class DevAccountSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DevAccountSeeder.class);

    private record Seed(String email, String password, String fullName, String role) {}

    private static final Seed[] SEEDS = {
            new Seed("admin@bookstore.vn", "Admin@123", "Quản trị viên", "ADMIN"),
            new Seed("sales@bookstore.vn", "Sales@123", "Nhân viên bán hàng", "SALES_STAFF"),
            new Seed("shipper@bookstore.vn", "Shipper@123", "Nhân viên giao hàng", "SHIPPER"),
            new Seed("customer@bookstore.vn", "Customer@123", "Khách hàng mẫu", "CUSTOMER"),
    };

    private final AccountRepository accounts;
    private final RegisterAccountUseCase register;

    DevAccountSeeder(AccountRepository accounts, RegisterAccountUseCase register) {
        this.accounts = accounts;
        this.register = register;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (var seed : SEEDS) {
            if (!accounts.existsByEmail(seed.email())) {
                register.handle(new RegisterAccountCommand(seed.email(), seed.password(), seed.fullName(), seed.role(), null));
                log.info("Đã tạo tài khoản mẫu {} ({})", seed.email(), seed.role());
            }
        }
    }
}
