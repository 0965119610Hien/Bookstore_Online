/**
 * Bản giả TẠM THỜI của cổng thuộc Dev 2, bật bằng profile {@code fake-ports}
 * (profile {@code dev} và {@code test} tự kéo theo, xem application.yml).
 * <p>
 * Xóa từng lớp khi module chủ đã merge cài đặt thật: nếu để cả hai, Spring báo trùng bean.
 * Cổng của Dev 1 (identity, profile) đã có cài đặt thật nên không còn bản giả.
 * <ul>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeBookQueryAdapter}: catalog (Dev 2)</li>
 *   <li>{@link com.bookstore.ordering.infrastructure.fake.FakeStockAdapter}: inventory (Dev 2)</li>
 * </ul>
 */
package com.bookstore.ordering.infrastructure.fake;
