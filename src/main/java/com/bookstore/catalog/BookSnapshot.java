package com.bookstore.catalog;

import java.util.UUID;

/**
 * Ảnh chụp thông tin sách cho module khác (Published Language). Chỉ chứa kiểu đơn giản.
 *
 * @param price  giá hiện tại, VND
 * @param active false khi sách đang HIDDEN (ngừng bán)
 */
public record BookSnapshot(UUID id, String title, String slug, String coverUrl, long price, boolean active) {
}
