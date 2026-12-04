package com.bookstore.identity;

import java.util.UUID;

/** Ảnh chụp shipper để NVBH chọn. Họ tên nằm ở profile nên chưa có ở đây. */
public record ShipperSnapshot(UUID id, String email) {
}
