package com.bookstore.identity;

import java.util.UUID;

/** Shipper đang hoạt động, để NVBH chọn khi xác nhận đơn. */
public record ShipperSummary(UUID id, String fullName, String email) {
}
