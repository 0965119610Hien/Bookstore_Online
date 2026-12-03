package com.bookstore.ordering.application;

import java.util.UUID;

/**
 * @param expectedTotal tổng tiền khách thấy ở trang thanh toán; khác tổng tính lại thì từ chối (409)
 */
public record PlaceOrderCommand(UUID customerId, UUID addressId, String note, long expectedTotal) {
}
