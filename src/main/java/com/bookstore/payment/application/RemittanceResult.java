package com.bookstore.payment.application;

/** Kết quả xác nhận nộp tiền: số khoản và tổng tiền (VND) đã chuyển sang REMITTED. */
public record RemittanceResult(int count, long amount) {
}
