# Module delivery, payment, dashboard (Dev 4)

Giao hàng COD, thu tiền mặt, trang tổng quan cho Admin. Quy ước chung: `CLAUDE.md`; thiết kế tổng: `TONG_HOP.md`; đơn hàng: `ORDERING.md`.

## 1. Quy tắc nghiệp vụ đã chốt

| Chủ đề | Quy tắc |
|---|---|
| Tạo chuyến giao | Khi NVBH xác nhận đơn (`OrderConfirmed`): một đơn đúng một chuyến giao, giao cho shipper NVBH đã chọn. Chụp lại mã đơn, người nhận, SĐT, địa chỉ, tiền COD |
| Thao tác shipper | Chỉ shipper được giao mới thấy và thao tác được chuyến giao (người khác nhận **404**, không lộ sự tồn tại). Nhận hàng, giao xong, khách trả (**bắt buộc lý do**, tối đa 500 ký tự) |
| Đồng bộ đơn hàng | Mỗi thao tác shipper đổi chuyến giao rồi gọi `OrderFulfillmentPort` **trong cùng giao dịch**. Ordering từ chối (đơn đã bị hủy, sai shipper) thì không có gì thay đổi, shipper nhận **422** kèm `detail` |
| Hủy / thất bại | NVBH hủy đơn đã xác nhận → chuyến giao CANCELLED; NVBH đánh dấu giao thất bại → FAILED (delivery nghe sự kiện, lý do lấy từ đơn) |
| Khoản thu | Mở khi đơn được xác nhận, số tiền = tổng đơn (gồm phí giao). Chỉ phương thức `CASH` (Strategy `PaymentMethod`, thêm phương thức mới chỉ cần thêm bean) |
| Thu tiền | Đơn giao xong (`OrderDelivered`) → COLLECTED, `collectedBy` = shipper giao. Shipper đang giữ tiền cho tới khi nộp về |
| Nộp tiền | NVBH/Admin xác nhận đã nhận tiền → REMITTED, `remittedTo` = người xác nhận, ghi `shared.audit_logs` (`CASH_REMITTED`). Xác nhận theo lô tối đa 100 khoản, **tất cả hoặc không** |
| Không thu | Hủy sau xác nhận, khách trả, giao thất bại → VOIDED. Tiền đã COLLECTED không bao giờ bị VOIDED |
| Dashboard | Chỉ ADMIN, chỉ đọc, không có bảng riêng: ghép số liệu từ `OrderStatsPort` (Dev 3) và `CashStatsPort` (payment) |

Vòng đời (State pattern, enum có bảng chuyển hợp lệ):

```
Delivery:    AWAITING_PICKUP → IN_TRANSIT (shipper nhận hàng) | CANCELLED (NVBH hủy đơn đã xác nhận)
             IN_TRANSIT      → DELIVERED (giao xong) | RETURNED (khách trả, có lý do) | FAILED (NVBH đánh dấu)
CashPayment: PENDING   → COLLECTED (đơn giao xong) | VOIDED (hủy sau xác nhận / khách trả / thất bại)
             COLLECTED → REMITTED (NVBH/Admin xác nhận nhận tiền)
```

| Đơn hàng | Chuyến giao | Khoản thu | Do ai |
|---|---|---|---|
| CONFIRMED | AWAITING_PICKUP | PENDING | NVBH xác nhận |
| SHIPPING | IN_TRANSIT | PENDING | Shipper nhận hàng |
| DELIVERED | DELIVERED | COLLECTED → REMITTED | Shipper giao xong; NVBH xác nhận nộp tiền |
| RETURNED | RETURNED | VOIDED | Shipper ghi khách trả |
| FAILED | FAILED | VOIDED | NVBH đánh dấu thất bại |
| CANCELLED (từ CONFIRMED) | CANCELLED | VOIDED | NVBH hủy |

## 2. REST API

Đăng nhập bằng JWT của identity; id người dùng luôn lấy từ token (`CurrentUser`), không nhận từ client. Tiền là số nguyên VND, thời gian ISO-8601 UTC. Danh sách trả `PagedModel` (`{ content, page: { number, size, totalElements, totalPages } }`, trang từ 0).

### Shipper (`ROLE_SHIPPER`)

| Method | URL | Body | Trả về |
|---|---|---|---|
| GET | `/api/shipper/deliveries?status&page&size` | – | `PagedModel<DeliverySummaryView>`: chỉ chuyến của mình, mới giao trước, tối đa 50/trang |
| GET | `/api/shipper/deliveries/{id}` | – | `DeliveryDetailView` |
| POST | `/api/shipper/deliveries/{id}/pick-up` | – | `DeliveryDetailView` (đơn → SHIPPING) |
| POST | `/api/shipper/deliveries/{id}/deliver` | – | `DeliveryDetailView` (đơn → DELIVERED) |
| POST | `/api/shipper/deliveries/{id}/return` | `{ reason }` | `DeliveryDetailView` (đơn → RETURNED) |

### NVBH, Admin (`ROLE_SALES_STAFF`, `ROLE_ADMIN`)

| Method | URL | Body | Trả về |
|---|---|---|---|
| GET | `/api/staff/payments?status&shipperId&q&page&size` | – | `PagedModel<CashPaymentView>`, mới tạo trước, tối đa 100/trang. `shipperId` lọc theo shipper đã thu; `q` khớp một phần mã đơn |
| GET | `/api/staff/payments/outstanding` | – | `ShipperCashView[]`: tiền COLLECTED gom theo shipper, nhiều nhất trước |
| GET | `/api/staff/payments/{id}` | – | `CashPaymentView` |
| POST | `/api/staff/payments/{id}/remit` | – | `CashPaymentView` |
| POST | `/api/staff/payments/remit` | `{ paymentIds: UUID[] }` (1..100) | `{ count, amount }` |

Email shipper: FE gọi `GET /api/staff/shippers` (ordering, chỉ shipper đang hoạt động). Shipper đã bị khóa thì hiện mã rút gọn.

### Admin (`ROLE_ADMIN`)

| Method | URL | Trả về |
|---|---|---|
| GET | `/api/admin/dashboard?from&to&top&lowStockThreshold` | `DashboardView`. `from`, `to` dạng `yyyy-MM-dd`, tính cả hai đầu, theo giờ Việt Nam; mặc định 30 ngày gần nhất, tối đa 366 ngày. `top` (1..50, mặc định 10) giới hạn số sách bán chạy, số shipper và số sách sắp hết. `lowStockThreshold` (0..1000, mặc định 5): sách **đang bán** có số bán được (`on_hand - reserved`) nhỏ hơn hoặc bằng ngưỡng là sắp hết; sách chưa từng nhập kho tính là 0 |

### Kiểu dữ liệu

```
DeliverySummaryView { id, orderId, orderNo, status, receiverName, receiverPhone, address, codAmount,
                      assignedAt, pickedUpAt, deliveredAt }
DeliveryDetailView  = DeliverySummaryView + { reason, closedAt, actions: string[] }
                      actions: AWAITING_PICKUP → ["PICK_UP"]; IN_TRANSIT → ["DELIVER", "RETURN"]; còn lại → []
CashPaymentView     { id, orderId, orderNo, amount, method, status, collectedBy, collectedAt,
                      remittedTo, remittedAt, voidedAt, createdAt }
ShipperCashView     { shipperId, count, amount }
RemittanceResult    { count, amount }
DashboardView       { range: { from, to, start, end, zone },
                      revenue: { orderCount, subtotal, total },          // đơn DELIVERED trong kỳ
                      ordersByStatus: { PENDING: n, ... },               // toàn bộ, đủ 8 trạng thái
                      bestSellers: [{ bookId, title, quantity, revenue }],
                      cash: { outstandingCount, outstandingAmount,       // đang ở chỗ shipper (hiện tại)
                              remittedCount, remittedAmount,             // đã nộp về trong kỳ
                              outstandingByShipper: [{ shipperId, count, amount }] },
                      stock: { activeBooks, hiddenBooks,                 // số đầu sách (hiện tại)
                               lowStockThreshold, lowStockCount,         // lowStockCount: tổng số sách sắp hết
                               lowStock: [{ bookId, title, onHand, reserved, available }] },  // ít nhất trước, tối đa top
                      generatedAt }
```

### Lỗi (ProblemDetail, luôn có `detail` tiếng Việt và `code`)

| HTTP | `code` |
|---|---|
| 400 | `VALIDATION_FAILED` (`errors: { reason \| paymentIds: message }`), id hoặc ngày sai định dạng |
| 401 / 403 | Chưa đăng nhập / sai role |
| 404 | `DELIVERY_NOT_FOUND` (kể cả chuyến của shipper khác), `PAYMENT_NOT_FOUND` |
| 409 | `CONCURRENT_MODIFICATION` (hai người cùng xác nhận một khoản, hai tab cùng thao tác một chuyến) |
| 422 | `DELIVERY_INVALID_TRANSITION`, `DELIVERY_STATUS_INVALID`, `DELIVERY_REASON_REQUIRED`, `PAYMENT_INVALID_TRANSITION`, `PAYMENT_STATUS_INVALID`, `PAYMENT_BATCH_EMPTY`, `PAYMENT_BATCH_TOO_LARGE`, `DASHBOARD_RANGE_INVALID`; lỗi từ ordering khi shipper thao tác (`ORDER_INVALID_TRANSITION`, `ORDER_WRONG_SHIPPER`) |

## 3. Dành cho các module khác

| Hợp đồng | Chủ | Dùng bởi | Ghi chú |
|---|---|---|---|
| `payment.CashStatsPort` | payment (Dev 4) | dashboard | `outstanding()` → `CashTotal(count, amount)` tiền COLLECTED; `outstandingByShipper(limit)` → `ShipperCash(shipperId, count, amount)[]`; `remitted(from, to)` → `CashTotal` theo `remitted_at` trong [from, to) |
| `catalog.BookStatsPort` | catalog (Dev 2) | dashboard | `countByStatus()` → `{ACTIVE, HIDDEN}` (luôn đủ 2 khóa); `activeBookIds()` → id sách đang bán |
| `inventory.StockStatsPort` | inventory (Dev 2) | dashboard | `lowStock(bookIds, threshold)` → `LowStockItem(bookId, onHand, reserved, available)[]`, chỉ trong các sách được hỏi, `available <= threshold`, ít nhất trước; sách chưa có dòng kho tính là 0 |

Dashboard dùng thêm `ordering.OrderStatsPort` (doanh thu, đơn theo trạng thái, sách bán chạy) và `catalog.BookQueryPort` (tên sách sắp hết). Hai cổng của Dev 2 ở trên do Dev 4 đề xuất chữ ký và cài trong module của Dev 2 theo `TONG_HOP.md` mục 3 (chỉ thêm file, không sửa code có sẵn); Dev 2 là chủ.

Delivery và payment **không phát sự kiện** và không phụ thuộc nhau. Delivery báo ngược cho ordering bằng `OrderFulfillmentPort` (không có `DeliveryStarted/Completed/Returned` như bản thiết kế cũ trong `BookStore_DDD.html`). Không nghe `OrderRejected`: đơn bị từ chối khi còn PENDING nên chưa có chuyến giao hay khoản thu.

## 4. Lưu trữ

- `V5__delivery.sql`: `delivery.deliveries`, `order_id` unique, FK sang `ordering.orders` và `identity.accounts`, CHECK cho trạng thái và mốc thời gian theo trạng thái (RETURNED phải có lý do...).
- `V6__payment.sql`: `payment.cash_payments`, `order_id` unique, `method` chỉ `CASH`, CHECK người thu/người nhận/mốc thời gian theo trạng thái.
- Cả hai bảng có `version` (optimistic lock). Đổi schema thì dựng lại DB dev: `docker compose down -v && docker compose up -d --build`.

### Dữ liệu mẫu (V9, sinh từ `tools/seed/gen_seed.py`)

Dựng DB là có sẵn, không cần thao tác gì: 19 chuyến giao, 19 khoản COD và nhật ký nộp tiền, mô phỏng đúng vòng đời 24 đơn mẫu.

| Phần | Có gì |
|---|---|
| Chuyến giao | Đủ 6 trạng thái. `shipper@bookstore.vn` có đủ cả 6 (chờ lấy, đang giao, đã giao, khách trả, thất bại, đã hủy); `hung.le@bookstore.vn` có chờ lấy, đang giao, đã giao |
| Tiền COD | 4 PENDING (đơn chưa giao), 3 COLLECTED (cả hai shipper đang giữ tiền), 9 REMITTED (có nhật ký `CASH_REMITTED`), 3 VOIDED |
| Dashboard | Đơn giao trong 27 ngày gần nhất (tính theo lúc dựng DB) nên kỳ mặc định 30 ngày có doanh thu, sách bán chạy, tiền đã nộp; 6 sách đang bán sắp hết (3 chưa từng nhập, 3 còn 1 đến 3 cuốn), 2 sách đã ẩn |

`CodSeedDataTest` kiểm tra dữ liệu mẫu khớp quy tắc: trạng thái đơn ↔ chuyến giao ↔ tiền, đúng shipper và số tiền, mỗi khoản đã nộp có đúng một nhật ký, mọi màn hình của Dev 4 đều có dữ liệu.

### Test tay (sau khi dựng lại DB)

Dựng lại DB để có dữ liệu mẫu mới nhất: `docker compose down -v && docker compose up -d --build`, rồi `mvn clean spring-boot:run` (`clean` để Flyway không gặp file migration tên cũ trong `target/`) và `npm run dev` ở frontend.

| Đăng nhập | Trang | Kiểm tra |
|---|---|---|
| `shipper@bookstore.vn` / `Shipper@123` | `/shipper/deliveries` | Đủ 6 trạng thái, lọc theo trạng thái. Mở chuyến "Chờ lấy hàng": Nhận hàng → Giao xong; chuyến "Đang giao": Khách trả bắt buộc lý do |
| `hung.le@bookstore.vn` / `Shipper@123` | `/shipper/deliveries` | Chỉ thấy chuyến của mình; mở link chuyến của shipper khác → không tìm thấy |
| `sales@bookstore.vn` / `Sales@123` | `/staff/payments` | Hai shipper đang giữ tiền; xác nhận nộp một khoản và cả lô; khoản đã nộp không chọn được |
| `sales@bookstore.vn` | `/staff/orders` | Xác nhận đơn chờ, chọn shipper → shipper đó thấy chuyến mới; đánh dấu thất bại → chuyến thất bại, tiền hủy, kho hoàn |
| `admin@bookstore.vn` / `Admin@123` | `/admin` | Doanh thu, đơn theo trạng thái, sách bán chạy, tiền shipper đang giữ, thẻ "Sách và tồn kho" (đang bán / đã ẩn / sắp hết); đổi khoảng ngày |
| `customer@bookstore.vn` / `Customer@123` | Trang sách, `/account/orders` | Đặt đơn rồi đi hết luồng trên; chỉ đánh giá được sau khi đơn đã giao |

## 5. Còn lại / giới hạn đã biết

- Listener chạy sau khi giao dịch của ordering commit, trong giao dịch riêng, có thể chạy lại (Event Publication Registry) nên đều idempotent. Nếu sự kiện đóng (hủy, thất bại, trả) tới khi chưa có chuyến giao/khoản thu, hoặc trạng thái lệch, listener chỉ ghi log WARN; đơn hàng vẫn là nguồn sự thật (shipper bấm nhận hàng sẽ bị ordering từ chối).
- `OrderDelivered` tới trước `OrderConfirmed` (listener mở khoản thu đang chờ chạy lại): payment mở và ghi COLLECTED ngay để tiền shipper giữ không mất dấu.
- Shipper chưa xem được danh sách sách trong đơn (chuyến giao không chụp dòng đơn); cần thì xin ordering thêm cổng đọc.
- `ordersByStatus` là số hiện tại, không theo kỳ (`OrderStatsPort.countByStatus()` không nhận khoảng thời gian).
- Danh sách sách sắp hết lấy id sách đang bán từ catalog rồi hỏi kho theo danh sách đó (không JOIN chéo schema); phù hợp quy mô hiện tại (hàng nghìn đầu sách).
- Test: domain JUnit thuần; `DeliveryPersistenceIntegrationTest`, `PaymentPersistenceIntegrationTest` (`@DataJpaTest` + Testcontainers); controller `@WebMvcTest`; tích hợp `DeliveryApiIntegrationTest`, `PaymentApiIntegrationTest`, `DashboardApiIntegrationTest`, `DashboardStockIntegrationTest` (hai cổng thống kê của Dev 2 và khối tồn kho), toàn luồng `CodFulfillmentFlowIntegrationTest` (gồm kiểm tra tồn kho: nhận hàng chốt xuất, khách trả/giao thất bại nhập lại, hủy nhả giữ chỗ; khách chỉ đánh giá được sau khi giao), và `CodSeedDataTest` cho dữ liệu mẫu.
