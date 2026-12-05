# Module ordering (Dev 3)

Giỏ hàng, đặt đơn, vòng đời đơn hàng. Quy ước chung: `CLAUDE.md`; thiết kế tổng: `TONG_HOP.md`.

## 1. Quy tắc nghiệp vụ đã chốt

| Chủ đề | Quy tắc |
|---|---|
| Giỏ hàng | Chỉ CUSTOMER. Mỗi khách một giỏ, tạo khi thêm sách lần đầu. Giỏ không lưu giá, luôn hiện giá hiện tại |
| Số lượng | Tối đa **10 cuốn/đầu sách** (khi thêm vào giỏ và khi đặt). Không thêm quá số tồn |
| Phí giao hàng | **30.000đ**, miễn phí khi tạm tính từ **300.000đ** (`app.ordering.shipping.*`, Strategy `ShippingFeePolicy`) |
| Đặt hàng | Đặt **toàn bộ giỏ**; thành công thì giỏ trống. Địa chỉ chọn từ sổ địa chỉ của profile (`AddressQueryPort.findAddress`, địa chỉ của người khác coi như không có), chụp vào đơn dạng `số nhà đường, phường, quận, tỉnh` |
| Đổi giá | FE gửi `expectedTotal`; tổng tính lại khác thì **409** kèm `newTotal`, khách xác nhận lại |
| Sách lỗi | Sách ngừng bán / không đủ tồn: **chặn**, trả **422** kèm `issues` nêu rõ từng sách |
| Giữ chỗ | Lưu đơn rồi giữ chỗ kho trong cùng giao dịch; giữ chỗ lỗi (người khác vừa mua hết) thì rollback, không có đơn |
| Hủy (khách) | Chỉ đơn của mình, chỉ khi PENDING, **bắt buộc lý do** |
| NVBH/Admin | Xác nhận (chọn shipper đang hoạt động, `AccountQueryPort.isActiveShipper`), từ chối, hủy (PENDING/CONFIRMED), đánh dấu FAILED (SHIPPING). Từ chối/hủy/FAILED bắt buộc lý do |
| Shipper | Chỉ shipper được chọn mới chuyển được đơn (qua `OrderFulfillmentPort`). RETURNED bắt buộc lý do |
| Mã đơn | `DH` + yyMMdd (giờ VN) + số thứ tự, vd `DH261204000123` |

Vòng đời và tác động kho:

| Chuyển | Ai | Kho (`StockReservationPort`, cùng giao dịch) | Sự kiện |
|---|---|---|---|
| đặt → PENDING | Khách | `reserve` | – |
| PENDING → CONFIRMED | NVBH | – | `OrderConfirmed` |
| PENDING → REJECTED | NVBH | `release` | `OrderRejected` |
| PENDING/CONFIRMED → CANCELLED | Khách (chỉ PENDING) / NVBH | `release` | `OrderCancelled` |
| CONFIRMED → SHIPPING | Shipper (delivery gọi) | `commit` | `OrderShipping` |
| SHIPPING → DELIVERED | Shipper (delivery gọi) | – | `OrderDelivered` |
| SHIPPING → RETURNED | Shipper (delivery gọi) | `restock` | `OrderReturned` |
| SHIPPING → FAILED | NVBH | `restock` | `OrderFailed` |

## 2. REST API

Đăng nhập bằng JWT của identity; controller lấy người dùng bằng `CurrentUser.get()`. Tiền là số nguyên VND, thời gian ISO-8601 UTC. Danh sách trả `PagedModel` (`{ content, page: { number, size, totalElements, totalPages } }`, trang từ 0, tối đa 50/trang, mới nhất trước).

### Khách hàng (`ROLE_CUSTOMER`)

| Method | URL | Body | Trả về |
|---|---|---|---|
| GET | `/api/cart` | – | `CartView` |
| POST | `/api/cart/items` | `{ bookId, quantity }` | `CartView` |
| PUT | `/api/cart/items/{bookId}` | `{ quantity }` | `CartView` |
| DELETE | `/api/cart/items/{bookId}` | – | `CartView` |
| DELETE | `/api/cart` | – | `CartView` (rỗng) |
| GET | `/api/checkout/preview` | – | `{ cart: CartView, paymentMethod: "CASH" }`. Sổ địa chỉ: FE gọi `GET /api/profile` (`addresses`, mặc định đứng đầu) |
| POST | `/api/orders` | `{ addressId, note?, expectedTotal }` | **201** `{ id, orderNo, total }` |
| GET | `/api/orders?page&size` | – | `PagedModel<OrderSummaryView>` |
| GET | `/api/orders/{id}` | – | `OrderDetailView` (`actions`: `["CANCEL"]` khi PENDING) |
| POST | `/api/orders/{id}/cancel` | `{ reason }` | `OrderDetailView` |

### NVBH, Admin (`ROLE_SALES_STAFF`, `ROLE_ADMIN`)

| Method | URL | Body | Trả về |
|---|---|---|---|
| GET | `/api/staff/orders?status&q&page&size` | – | `PagedModel<OrderSummaryView>`; `q` khớp một phần mã đơn hoặc SĐT |
| GET | `/api/staff/orders/{id}` | – | `OrderDetailView` (`actions` ⊂ `CONFIRM, REJECT, CANCEL, FAIL`) |
| POST | `/api/staff/orders/{id}/confirm` | `{ shipperId }` | `OrderDetailView` |
| POST | `/api/staff/orders/{id}/reject` | `{ reason }` | `OrderDetailView` |
| POST | `/api/staff/orders/{id}/cancel` | `{ reason }` | `OrderDetailView` |
| POST | `/api/staff/orders/{id}/fail` | `{ reason }` | `OrderDetailView` |
| GET | `/api/staff/shippers` | – | `[{ id, email }]` (identity chưa có họ tên) |

### Công khai (Guest)

| Method | URL | Trả về |
|---|---|---|
| GET | `/api/books/best-sellers?limit&days` | `BestSellerView[]`, nhiều nhất trước. Tính trên đơn DELIVERED; bỏ sách đã ẩn. `limit` 1..20 (mặc định 8), `days` bỏ trống là mọi thời gian |

### Kiểu dữ liệu

```
CartView      { lines: Line[], totalQuantity, subtotal, shippingFee, total, freeShippingThreshold,
                maxQuantityPerBook, issues: CheckoutIssue[] }
  Line        { bookId, title, slug, coverUrl, unitPrice, quantity, lineTotal, active, availableQuantity }
CheckoutIssue { bookId?, title?, type, message, available? }
                type: CART_EMPTY | BOOK_UNAVAILABLE | MAX_QUANTITY_EXCEEDED | OUT_OF_STOCK | PRICE_CHANGED
BestSellerView { bookId, title, slug, coverUrl, price, soldQuantity, availableQuantity }   (tên/giá hiện tại của catalog)
OrderSummaryView { id, orderNo, status, total, totalQuantity, receiverName, receiverPhone, placedAt }
OrderDetailView  { id, orderNo, customerId, status, paymentMethod, receiverName, receiverPhone, shippingAddress,
                   subtotal, shippingFee, total, note, reason, handledBy, shipperId, placedAt, confirmedAt,
                   deliveredAt, lines: [{ id, bookId, title, unitPrice, quantity, lineTotal }],
                   history: [{ fromStatus, toStatus, actorRole, reason, createdAt }], actions: string[] }
```

### Lỗi (ProblemDetail, luôn có `detail` tiếng Việt và `code`)

Phần lớn do `GlobalExceptionHandler` của shared; `OrderingExceptionHandler` chỉ thêm `issues` và `newTotal`.

| HTTP | Khi nào | Thêm |
|---|---|---|
| 400 | Sai dữ liệu đầu vào | `errors: { field: message }` |
| 401 / 403 | Chưa đăng nhập (`AUTH_UNAUTHENTICATED`) / sai role (`ACCESS_DENIED`) | – |
| 404 | `*_NOT_FOUND` (kể cả đơn của người khác) | – |
| 409 | `ORDER_PRICE_CHANGED` | `newTotal` |
| 409 | `CONCURRENT_MODIFICATION` (hai người cùng sửa một đơn) | – |
| 422 | `CHECKOUT_REJECTED` | `issues: CheckoutIssue[]` |
| 422 | Vi phạm quy tắc khác (`ORDER_INVALID_TRANSITION`, `CART_OUT_OF_STOCK`, `CART_MAX_QUANTITY`, `ORDER_SHIPPER_INVALID`...) | – |

## 3. Dành cho các module khác

| Bạn là | Dùng | Ghi chú |
|---|---|---|
| delivery (Dev 4) | Nghe `OrderConfirmed`, `OrderCancelled` (khi `wasConfirmed()`), `OrderFailed`. Gọi `OrderFulfillmentPort.markShipping/markDelivered/markReturned` trong giao dịch của delivery | Ném `DomainException` nếu đơn đã bị hủy hoặc sai shipper: để giao dịch rollback và báo shipper |
| payment (Dev 4) | Nghe `OrderConfirmed` (tạo PENDING, `codAmount`), `OrderDelivered` (COLLECTED, `shipperId`), `OrderCancelled` (khi `wasConfirmed()`), `OrderReturned`, `OrderFailed` (VOIDED) | |
| review (Dev 2) | `PurchaseVerifierPort.findDeliveredLine(accountId, orderLineId)` → `PurchasedLine(orderLineId, orderId, bookId)` | Lấy bookId từ đây, không tin client |
| inventory (Dev 2) | Cài `StockReservationPort` với `@Transactional(propagation = MANDATORY)` | `reserve` cần dòng `ordering.orders` đã có (ordering đã flush) |
| dashboard (Dev 4) | `OrderStatsPort`: `countByStatus`, `revenue(from, to)` (đơn DELIVERED theo `delivered_at`; có cả `subtotal` và `total`), `bestSellers` | |

## 4. Dữ liệu thật, không còn cổng giả

Catalog, inventory (Dev 2) đã có cài đặt PostgreSQL thật; profile `fake-ports` và các lớp giả đã xóa. Ordering gọi thẳng `BookQueryPort` và `StockReservationPort` thật, nên sách trong giỏ/đơn phải có trong `catalog.books` (FK) và đặt đơn thì giữ kho thật.

Dữ liệu mẫu nằm trong `V9__seed_data.sql`, chạy khi dựng DB (`docker compose up -d --build`); test tích hợp không nạp file này:
- 13 tài khoản. Mật khẩu theo role: `Admin@123`, `Sales@123`, `Shipper@123`, `Customer@123` (vd `customer@bookstore.vn`, `sales@bookstore.vn`, `shipper@bookstore.vn`, `admin@bookstore.vn`). `tuan.pham@bookstore.vn` (shipper) và `khoa.do@example.com` (khách) bị khóa.
- 100 sách crawl từ Open Library (bản tiếng Việt), cuốn nào cũng có ảnh bìa. 14 tựa sách in cũ không có ISBN dùng mã edition Open Library (`OL…M`). 2 sách ẩn, 3 sách chưa nhập kho (hết hàng), 3 sách gần hết.
- 24 đơn đủ 8 trạng thái trong 27 ngày gần nhất (thời gian tính lùi từ lúc dựng DB), kèm giữ chỗ, sổ kho, chuyến giao, khoản thu COD, đánh giá khớp nhau. Giỏ của `dung.pham@example.com` có một sách đã ẩn (thử chặn đặt hàng).
- File sinh bằng `tools/seed/gen_seed.py` (xem `tools/seed/README.md`), không sửa tay. Đổi schema làm hỏng seed thì `SeedDataMigrationTest` báo lỗi.

Test tích hợp tạo sách thật bằng `IntegrationTestBase.createBookInStock(title, price, stock)` (qua API của NVBH) và `hideBook(id)`; mỗi test dùng sách riêng nên không giành tồn của nhau. Unit test (domain, `CheckoutFacadeTest`, `OrderingControllersTest`) vẫn dùng bản giả trong bộ nhớ để chạy nhanh.

## 5. Còn lại / giới hạn đã biết
- `V3__ordering.sql` có FK sang `identity.accounts` (khách, NVBH, shipper, người đổi trạng thái) và `catalog.books` (dòng giỏ, dòng đơn). Dự án cố định 10 file migration (V0..V8 schema, V9 dữ liệu mẫu), chưa deploy nên sửa thẳng file rồi dựng lại DB.
- Ràng buộc DB làm lưới an toàn cho quy tắc domain: số lượng 1..10, `total = subtotal + shipping_fee`, mỗi sách một dòng đơn, có shipper từ CONFIRMED trở đi, DELIVERED phải có `delivered_at`.
- `ShipperView` chỉ có email: muốn hiện họ tên thì identity/profile cần thêm trường vào `ShipperSnapshot` (chỉ thêm).
- Test tích hợp ordering: `OrderingFlowIntegrationTest` kế thừa `IntegrationTestBase` (JWT, địa chỉ, sách, kho thật; kiểm tra cả giữ/nhả/xuất kho và bán chạy); `OrderingPersistenceIntegrationTest` dùng `@DataJpaTest` + Testcontainers.
- FE: đơn DELIVERED hiện form đánh giá từng dòng (`OrderLineReviewForm` của Dev 2); trang chủ có mục "Sách bán chạy".
