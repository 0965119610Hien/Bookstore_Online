package com.bookstore.identity.application.query;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Đọc danh sách tài khoản cho màn hình Admin (không dựng aggregate). */
public interface AccountQueries {

    /** Các bộ lọc null hoặc rỗng thì bỏ qua. `keyword` tìm theo một phần email, không phân biệt hoa thường. */
    Page<AccountView> search(String role, String status, String keyword, Pageable pageable);
}
