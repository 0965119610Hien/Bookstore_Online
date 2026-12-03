/**
 * Bản giả TẠM THỜI của cổng thuộc module khác, bật bằng profile {@code fake-ports}
 * (profile {@code dev} tự kéo theo, xem application.yml).
 * <p>
 * Xóa từng lớp khi module chủ đã merge cài đặt thật: nếu để cả hai, Spring báo trùng bean.
 * <ul>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeBookQueryAdapter}: catalog (Dev 2)</li>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeStockAdapter}: inventory (Dev 2)</li>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeAddressAdapter}: profile (Dev 1)</li>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeAccountAdapter}: identity (Dev 1)</li>
 * </ul>
 */
package com.bookstore.ordering.infrastructure.fake;
