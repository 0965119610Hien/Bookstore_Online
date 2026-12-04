package com.bookstore.payment.application.query;

import java.util.UUID;

/** Tiền một shipper đã thu nhưng chưa nộp về (các khoản COLLECTED). */
public record ShipperCashView(UUID shipperId, long count, long amount) {
}
