package com.bookstore.ordering.domain.order;

import java.time.Instant;

/** Sinh mã đơn duy nhất. Cài đặt ở infrastructure (dùng sequence của PostgreSQL). */
public interface OrderNumberGenerator {
    OrderNumber next(Instant now);
}
