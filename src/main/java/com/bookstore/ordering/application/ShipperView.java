package com.bookstore.ordering.application;

import java.util.UUID;

/** Shipper đang hoạt động để NVBH chọn. Identity chưa có họ tên (nằm ở profile), nên hiện email. */
public record ShipperView(UUID id, String email) {
}
