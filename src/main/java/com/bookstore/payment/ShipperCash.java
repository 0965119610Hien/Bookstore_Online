package com.bookstore.payment;

import java.util.UUID;

/** Tiền một shipper đã thu nhưng chưa nộp về cửa hàng. */
public record ShipperCash(UUID shipperId, long count, long amount) {
}
