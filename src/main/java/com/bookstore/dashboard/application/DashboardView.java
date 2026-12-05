package com.bookstore.dashboard.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Số liệu tổng quan cho Admin, chỉ đọc. Tiền là VND.
 *
 * @param range          khoảng ngày áp dụng cho doanh thu, sách bán chạy, tiền đã nộp
 * @param revenue        đơn DELIVERED trong kỳ (theo thời điểm giao)
 * @param ordersByStatus số đơn hiện có theo từng trạng thái (toàn bộ, không theo kỳ), đủ 8 trạng thái
 * @param bestSellers    sách bán chạy trong kỳ, nhiều nhất trước
 * @param cash           tiền COD: đang ở chỗ shipper (hiện tại) và đã nộp về trong kỳ
 * @param stock          đầu sách và sách sắp hết hàng (hiện tại, không theo kỳ)
 * @param generatedAt    thời điểm lấy số liệu
 */
public record DashboardView(Range range, Revenue revenue, Map<String, Long> ordersByStatus,
                            List<BestSeller> bestSellers, Cash cash, Stock stock, Instant generatedAt) {

    /**
     * @param from  ngày đầu (tính cả), theo giờ Việt Nam
     * @param to    ngày cuối (tính cả), theo giờ Việt Nam
     * @param start mốc bắt đầu [start, end) theo UTC
     * @param end   mốc kết thúc (0 giờ ngày sau {@code to})
     */
    public record Range(LocalDate from, LocalDate to, Instant start, Instant end, String zone) {}

    public record Revenue(long orderCount, long subtotal, long total) {}

    public record BestSeller(UUID bookId, String title, long quantity, long revenue) {}

    public record Cash(long outstandingCount, long outstandingAmount, long remittedCount, long remittedAmount,
                       List<ShipperCash> outstandingByShipper) {}

    public record ShipperCash(UUID shipperId, long count, long amount) {}

    /**
     * @param activeBooks       số đầu sách đang bán
     * @param hiddenBooks       số đầu sách đã ẩn (ngừng bán)
     * @param lowStockThreshold ngưỡng: sách đang bán có số bán được nhỏ hơn hoặc bằng ngưỡng là sắp hết
     * @param lowStockCount     tổng số sách sắp hết (kể cả hết hẳn)
     * @param lowStock          các sách sắp hết, ít nhất trước, tối đa {@code top} cuốn
     */
    public record Stock(long activeBooks, long hiddenBooks, int lowStockThreshold, long lowStockCount,
                        List<LowStockBook> lowStock) {}

    /** {@code available = onHand - reserved} (đã trừ phần đang giữ cho đơn chưa giao). */
    public record LowStockBook(UUID bookId, String title, int onHand, int reserved, int available) {}
}
