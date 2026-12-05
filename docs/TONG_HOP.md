# Bookstore online: tổng hợp thiết kế và phân công

Web bán sách online. Java 21, Spring Boot 3, PostgreSQL. **Modular Monolith + DDD**, mỗi module theo Hexagonal (domain, application, infrastructure, web). Thanh toán **chỉ bằng tiền mặt (COD)**.

Tài liệu đi kèm: `BookStore_DDD.html` (sơ đồ tương tác), `bookstore.dbml` (dán vào [dbdiagram.io](https://dbdiagram.io/d)).

## 1. Các quyết định đã chốt

| Chủ đề | Quyết định |
|---|---|
| Role | 4 role có tài khoản: `ADMIN`, `SALES_STAFF` (NVBH), `CUSTOMER`, `SHIPPER`. **Guest** không có tài khoản, chỉ dùng API công khai |
| Xác thực | JWT: access token 15 phút, refresh token 7 ngày, lưu dạng băm, xoay vòng mỗi lần refresh, thu hồi được |
| Tài khoản và hồ sơ | Tách `identity` (đăng nhập, role) và `profile` (họ tên, SĐT, sổ địa chỉ) |
| Sách và kho | Tách `catalog` (thông tin, giá) và `inventory` (tồn, giữ chỗ, sổ nhập xuất). Kho do **Admin và NVBH** quản lý |
| Giao hàng | NVBH chọn shipper khi xác nhận đơn |
| Thanh toán | Chỉ `CASH` (COD): shipper thu khi giao, sau đó nộp về cửa hàng, NVBH xác nhận |
| Trả hàng (`RETURNED`) | Khách **không hài lòng với sách**, bắt buộc lý do, shipper ghi nhận |
| Thất bại (`FAILED`) | **NVBH** quyết định không giao thành công vì lý do riêng, bắt buộc lý do |
| Đánh giá | Chỉ khách đã nhận hàng, mỗi dòng đơn một lần. **NVBH và Admin** kiểm duyệt (ẩn/hiện kèm lý do) |
| Dashboard | Chỉ Admin, chỉ đọc |
| CSDL | Một PostgreSQL, mỗi module một schema, **FK thật** kể cả chéo module |

## 2. Phân quyền

| Chức năng | Guest | Customer | Sales | Shipper | Admin |
|---|:-:|:-:|:-:|:-:|:-:|
| Xem, tìm sách, xem đánh giá | ✔ | ✔ | ✔ | ✔ | ✔ |
| Đăng ký, đăng nhập | ✔ | | | | |
| Sửa hồ sơ, sổ địa chỉ của mình | | ✔ | ✔ | ✔ | ✔ |
| Giỏ hàng, đặt đơn, hủy đơn khi PENDING, xem đơn của mình | | ✔ | | | |
| Viết đánh giá (sau DELIVERED) | | ✔ | | | |
| Quản lý sách, nhập/xuất kho | | | ✔ | | ✔ |
| Hàng đợi đơn: xác nhận, từ chối, chọn shipper, đánh dấu FAILED | | | ✔ | | ✔ |
| Xem đơn được giao, cập nhật SHIPPING/DELIVERED/RETURNED, thu tiền | | | | ✔ | |
| Xác nhận tiền shipper đã nộp | | | ✔ | | ✔ |
| Xem mọi đánh giá, ẩn/hiện đánh giá vi phạm | | | ✔ | | ✔ |
| CRUD tài khoản, khóa/mở, đổi role | | | | | ✔ |
| Dashboard | | | | | ✔ |

## 3. Module và phụ thuộc

```mermaid
flowchart LR
    identity -. AccountRegistered .-> profile
    ordering --> catalog
    ordering --> inventory
    ordering --> profile
    ordering --> identity
    inventory --> catalog
    review --> ordering
    delivery --> ordering
    ordering -. OrderConfirmed/Cancelled/Failed .-> delivery
    ordering -. OrderConfirmed/Cancelled/Delivered/Returned/Failed .-> payment
    review -. ReviewPublished/Hidden .-> catalog
    dashboard --> ordering
    dashboard --> inventory
    dashboard --> catalog
    dashboard --> payment
```

Mũi tên liền là gọi trực tiếp qua cổng công khai. Mũi tên đứt là sự kiện miền (từ bên phát sang bên nghe).

> **Sửa ngày 04/12/2026:** bản đầu cho rằng "chiều ngược lại đi bằng sự kiện nên không có vòng". Điều này **sai với Spring Modulith**: module nghe sự kiện phải import record sự kiện, nên nó **phụ thuộc** module phát. Đã thử: delivery nghe `OrderConfirmed` và ordering nghe `DeliveryStarted` thì `ModularityTests` báo `Cycle detected: delivery -> ordering -> delivery`. Vì vậy:
> - ordering gọi thẳng inventory qua `StockReservationPort` cho cả giữ chỗ, nhả, chốt xuất, nhập lại (cùng giao dịch với đơn), inventory **không** nghe sự kiện `Order*`;
> - delivery gọi `ordering.OrderFulfillmentPort` khi shipper nhận hàng, giao xong, khách trả, thay cho sự kiện `DeliveryStarted/Completed/Returned`;
> - payment nghe sự kiện của ordering (`OrderDelivered`, `OrderReturned`...) thay vì của delivery.

Quy tắc:
- **Mọi phụ thuộc (gọi cổng và nghe sự kiện) chỉ đi một chiều**: `catalog, identity, profile` → `inventory` → `ordering` → `review`, `delivery`, `payment` → `dashboard`. Module "sau" được gọi cổng hoặc nghe sự kiện của module "trước", không bao giờ ngược lại. Cần báo ngược thì module sau gọi cổng của module trước.
- **Lưu ý cho Dev 2:** `catalog` nghe `ReviewPublished/Hidden` (catalog → review) trong khi review → ordering → catalog sẽ thành vòng. Nên để review gọi một cổng của catalog (ví dụ `BookRatingPort.applyRating`) thay vì phát sự kiện.
- Module chỉ gọi nhau qua **cổng ở gốc package** hoặc qua sự kiện. Entity JPA chỉ giữ `UUID` của module khác (không `@ManyToOne` chéo module), không JOIN bảng của module khác.
- `dashboard` chỉ gọi `*StatsPort`, không module nào phụ thuộc vào nó.
- Kiểm tra tự động: `ApplicationModules.verify()` (Spring Modulith) và ArchUnit chạy trong `mvn test`.

### Cổng công khai

| Cổng | Chủ | Người dùng | Việc làm |
|---|---|---|---|
| `BookQueryPort` | catalog | ordering, inventory | `findByIds(ids)` → `Map<UUID, BookSnapshot>` (kèm cờ `active`), `exists(id)` |
| `StockReservationPort` | inventory | ordering | `reserve(orderId, lines)` (ném `OutOfStockException`), `release`, `commit`, `restock` theo `orderId`, `availableQuantities(ids)`. Chạy trong giao dịch của ordering |
| `AddressQueryPort` | profile | ordering | `findAddress(accountId, addressId)` → `Optional<AddressSnapshot>` (rỗng nếu không thuộc tài khoản). Sổ địa chỉ cho FE lấy ở `GET /api/profile` |
| `AccountQueryPort` | identity | ordering | `isActiveShipper(id)`, `listShippers()` → `ShipperSnapshot(id, email)` để NVBH chọn shipper |
| `OrderFulfillmentPort` | ordering | delivery | `markShipping`, `markDelivered`, `markReturned(reason)`: shipper báo tiến trình giao |
| `PurchaseVerifierPort` | ordering | review | `hasDelivered(accountId, orderLineId)`, `findDeliveredLine(...)` → `PurchasedLine` (kèm bookId) |
| `OrderStatsPort`, `StockStatsPort`, `BookStatsPort`, `CashStatsPort` | ordering, inventory, catalog, payment | dashboard | Số liệu tổng hợp chỉ đọc |

## 4. Vòng đời đơn hàng

```mermaid
stateDiagram-v2
    [*] --> PENDING: Customer đặt đơn
    PENDING --> REJECTED: Sales (lý do)
    PENDING --> CANCELLED: Customer
    PENDING --> CONFIRMED: Sales chọn shipper
    CONFIRMED --> CANCELLED: Sales
    CONFIRMED --> SHIPPING: Shipper nhận hàng
    SHIPPING --> DELIVERED: Shipper thu tiền
    SHIPPING --> RETURNED: Shipper (lý do khách không hài lòng)
    SHIPPING --> FAILED: Sales (lý do)
```

| Chuyển trạng thái | Tồn kho (ordering gọi `StockReservationPort`, cùng giao dịch) | Tiền mặt (`CashPayment`) |
|---|---|---|
| đặt đơn → PENDING | Giữ chỗ `reserved += qty` (đồng bộ, cùng giao dịch) | – |
| PENDING → REJECTED, → CANCELLED | Nhả giữ chỗ | `VOIDED` nếu đã tạo |
| PENDING → CONFIRMED | Giữ nguyên | Tạo `PENDING`, số tiền COD = tổng đơn |
| CONFIRMED → SHIPPING | Chốt xuất: `onHand -= qty, reserved -= qty`, ghi `SALE_OUT` | – |
| SHIPPING → DELIVERED | – | `COLLECTED` |
| SHIPPING → RETURNED / FAILED | Nhập lại: `onHand += qty`, ghi `RETURN_IN` | `VOIDED` |
| sau DELIVERED, shipper nộp tiền | – | `COLLECTED → REMITTED` (NVBH xác nhận) |

Giữ chỗ bằng câu lệnh nguyên tử: `UPDATE stock_items SET reserved = reserved + :q WHERE book_id = :id AND on_hand - reserved >= :q` (0 dòng bị ảnh hưởng nghĩa là hết hàng).

### Sự kiện miền

| Sự kiện | Phát | Nghe | Hiệu ứng |
|---|---|---|---|
| `AccountRegistered` | identity | profile | Tạo hồ sơ rỗng |
| `OrderConfirmed` | ordering | delivery, payment | Tạo `Delivery` (kèm shipperId, địa chỉ, tiền COD) và `CashPayment(PENDING)` |
| `OrderRejected` | ordering | (chưa ai) | Kho đã nhả trong giao dịch của ordering |
| `OrderCancelled` | ordering | delivery, payment | Hủy chuyến giao, `VOIDED` (chỉ khi `wasConfirmed()`); kho đã nhả |
| `OrderShipping` | ordering | (chưa ai) | Kho đã chốt xuất trong giao dịch của ordering |
| `OrderDelivered` | ordering | payment | `COLLECTED` (collectedBy = shipperId) |
| `OrderReturned` | ordering | payment | `VOIDED`; kho đã nhập lại |
| `OrderFailed` | ordering | delivery, payment | Delivery → FAILED, `VOIDED`; kho đã nhập lại |
| `ReviewPublished`, `ReviewHidden` | review | catalog | Tính lại `rating_avg`, `rating_count` (xem lưu ý vòng phụ thuộc ở mục 3) |

Shipper nhận hàng, giao xong, khách trả: delivery cập nhật `Delivery` rồi gọi `OrderFulfillmentPort` trong cùng giao dịch (không còn sự kiện `DeliveryStarted/Completed/Returned`).

Triển khai: `ApplicationEventPublisher` + `@ApplicationModuleListener` (Spring Modulith). Nên bật Event Publication Registry để không mất sự kiện khi lỗi.

## 5. Design pattern (11)

| Pattern | Dùng ở đâu | Module | Mức |
|---|---|---|---|
| State | Vòng đời Order (8 trạng thái), Delivery, CashPayment | ordering, delivery, payment | Nên có |
| Observer / Domain Event | Giao tiếp ngược chiều giữa module | toàn hệ thống | Nên có |
| Hexagonal (Ports & Adapters) | Repository là interface ở domain, JPA là adapter | mọi module | Nên có |
| Facade | `CheckoutFacade` (đặt đơn), `AuthFacade` | ordering, identity | Nên có |
| Factory Method | `OrderFactory.fromCart(...)` dựng Order đã chốt giá và ảnh chụp địa chỉ | ordering | Nên có |
| Proxy | `@PreAuthorize` và kiểm quyền sở hữu (khách chỉ thấy đơn của mình, shipper chỉ đơn được giao) | identity, web | Nên có |
| Chain of Responsibility | Chuỗi `PlacementRule` khi đặt đơn; `SecurityFilterChain` | ordering, identity | Khá nên |
| Strategy | `PaymentMethod` (hiện chỉ tiền mặt), `ShippingFeePolicy` | payment, ordering | Khá nên |
| Specification | `BookSpecifications` (lọc theo từ khóa, danh mục, giá, còn hàng) | catalog | Khá nên |
| Ledger (sổ chỉ thêm) | `StockMovement` | inventory | Khá nên |
| Anti-Corruption (Snapshot DTO) | `BookSnapshot`, `AddressSnapshot` | ordering | Khá nên |

## 6. Cơ sở dữ liệu

Mỗi module một schema PostgreSQL, **FK thật** ở mọi nơi. Chi tiết trong `bookstore.dbml`. Tiền là `bigint` (VND).

| Schema | Bảng |
|---|---|
| `identity` | `accounts`, `refresh_tokens` |
| `profile` | `user_profiles`, `addresses` |
| `catalog` | `authors`, `publishers`, `categories`, `books`, `book_authors`, `book_categories` |
| `ordering` | `carts`, `cart_items`, `orders`, `order_items`, `order_status_history` |
| `inventory` | `stock_items`, `stock_reservations`, `stock_movements` |
| `delivery` | `deliveries` |
| `payment` | `cash_payments` |
| `review` | `reviews` |
| `shared` | `audit_logs` |

Điểm cần nhớ:
- `order_items` lưu `title_snapshot`, `unit_price`; `orders` lưu ảnh chụp địa chỉ. Đổi giá, sửa hoặc xóa địa chỉ không làm đổi đơn cũ.
- `stock_items` cần `CHECK (on_hand >= reserved AND reserved >= 0)` (thêm trong migration). `stock_movements` chỉ thêm, không sửa.
- `deliveries.order_id` và `cash_payments.order_id` đều `unique`; `reviews.order_item_id` `unique`.
- FK dùng `ON DELETE RESTRICT`. Sách và tài khoản không xóa cứng mà đổi `status`.
- **Thứ tự migration theo hướng FK:** V0 identity, V1 profile, V2 catalog, V3 ordering, V4 inventory, V5 delivery, V6 payment, V7 review, V8 shared; V9 dữ liệu mẫu (seed).

## 7. Cấu trúc thư mục

```
src/main/java/com/bookstore/
├─ BookstoreApplication.java
├─ shared/            domain (AggregateRoot, DomainEvent, DomainException), application, infrastructure
├─ identity/  profile/  catalog/  inventory/  review/  ordering/  delivery/  payment/  dashboard/
│    ├─ <Cổng, sự kiện, DTO snapshot công khai>     ở gốc package module
│    ├─ domain/           aggregate, entity, value object, interface repository
│    ├─ application/      use case, facade, listener sự kiện, @Transactional
│    ├─ infrastructure/   entity JPA, adapter repository, security (identity)
│    └─ web/              controller, request/response DTO
src/main/resources/db/migration/   V0 … V9
src/test/java/com/bookstore/architecture/   ModularityTests, LayerRulesTest
```

| Tầng | Được import | Không được import |
|---|---|---|
| `domain` | Chỉ `shared.domain` và JDK | Spring, JPA, Jackson, tầng khác |
| `application` | `domain` của mình, cổng công khai của module khác | `infrastructure`, `web` |
| `infrastructure` | `domain`, `application` | `web` |
| `web` | `application` | `domain` trực tiếp |

Lưu ý: package không thể đặt tên `interface` (từ khóa Java), nên tầng giao diện là `web`.

## 8. Phân công 4 người

| Phần | Người | Module | Migration |
|---|---|---|---|
| 1 | Dev 1 | `shared`, `identity`, `profile` + khung dự án, CI | V0, V1, V8 |
| 2 | Dev 2 | `catalog`, `inventory`, `review` | V2, V4, V7 |
| 3 | Dev 3 | `ordering` | V3 |
| 4 | Dev 4 | `delivery`, `payment`, `dashboard` | V5, V6 |

`V9__seed_data.sql` (dữ liệu mẫu) dùng chung: sinh bằng script, ai đổi schema làm hỏng seed thì sửa seed trong cùng PR.

### Tuần 0: cả nhóm cùng làm
- [ ] Chốt "hợp đồng": interface cổng (mục 3), record sự kiện (mục 4), DTO snapshot. Đặt ở gốc package của module chủ.
- [ ] Viết SQL cho V0 đến V8 từ `bookstore.dbml` (mỗi người viết phần của mình, gộp một PR).
- [ ] Đặt tên tài khoản thật vào `.github/CODEOWNERS`; bật bảo vệ nhánh `main` (cần 1 review, CI xanh).
- [ ] Sau mốc này chỉ **thêm**, không đổi chữ ký cổng hoặc sự kiện mà không báo cả nhóm.

### Phần 1: Dev 1 (`shared`, `identity`, `profile`)
Cung cấp: JWT filter, `@PreAuthorize` theo role, `CurrentUser`, `AccountRegistered`, `AddressQueryPort`, `AccountQueryPort`. Không phụ thuộc ai.

- [ ] Khung dự án: CI GitHub Actions (`mvn verify`), `GlobalExceptionHandler` (ánh xạ `DomainException` sang 4xx), OpenAPI, bộ ghi `audit_logs`
- [ ] Đăng ký, đăng nhập, refresh (xoay vòng), đăng xuất, thu hồi token
- [ ] Admin: CRUD tài khoản, khóa/mở (khóa thì thu hồi mọi refresh token), đổi role
- [ ] `AccountQueryPort` (`isActiveShipper`, `listShippers`) cho Dev 3
- [ ] Profile: xem/sửa hồ sơ, CRUD sổ địa chỉ, địa chỉ mặc định, `AddressQueryPort`
- [ ] Listener `AccountRegistered` tạo hồ sơ rỗng
- [ ] Test: đăng nhập sai, token hết hạn, refresh dùng lại token cũ bị từ chối, phân quyền theo role

### Phần 2: Dev 2 (`catalog`, `inventory`, `review`)
Cung cấp: `BookQueryPort`, `StockReservationPort`, `BookStatsPort`, `StockStatsPort`, `ReviewPublished/Hidden`. Cần: `PurchaseVerifierPort` và sự kiện `Order*` của Dev 3 (dùng bản giả trước).

- [ ] Catalog: CRUD sách, tác giả, nhà xuất bản, danh mục; ẩn/hiện sách; API công khai cho Guest
- [ ] Tìm kiếm sách bằng `BookSpecifications` (từ khóa, danh mục, khoảng giá, còn hàng), phân trang
- [ ] `BookQueryPort` và `BookSnapshot`; listener `ReviewPublished/Hidden` cập nhật điểm trung bình
- [ ] Inventory: nhập kho, xuất kho thủ công, điều chỉnh (Admin và Sales), sổ `StockMovement`
- [ ] `StockReservationPort`: `reserve` giữ chỗ nguyên tử; `release`, `commit`, `restock` theo `orderId` (ordering gọi trực tiếp, `@Transactional(propagation = MANDATORY)`); `availableQuantities`
- [ ] **Test đồng thời:** nhiều luồng cùng đặt cuốn cuối cùng, chỉ một người thành công (Testcontainers)
- [ ] Review: tạo (kiểm tra đã nhận hàng qua `PurchaseVerifierPort`, mỗi dòng đơn một lần), sửa của mình, xem theo sách
- [ ] Kiểm duyệt (Sales và Admin): ẩn/hiện kèm lý do, lưu người thực hiện, phát sự kiện

### Phần 3: Dev 3 (`ordering`)
Cung cấp: `PurchaseVerifierPort`, `OrderStatsPort`, `OrderFulfillmentPort`, sự kiện `Order*`. Cần: `BookQueryPort`, `StockReservationPort` (Dev 2), `AddressQueryPort`, `AccountQueryPort` (Dev 1).

- [ ] Giỏ hàng: thêm, sửa số lượng, xóa, xem
- [ ] `Order` với `OrderStatus` (State), `OrderLine`, `StatusChange`, `OrderFactory`
- [ ] `CheckoutFacade`: chuỗi `PlacementRule` (giỏ rỗng, sách ẩn, số lượng tối đa, đủ tồn) → lấy giá → giữ chỗ → lưu, tất cả trong một giao dịch
- [ ] Customer: xem đơn của mình, hủy khi PENDING
- [ ] Sales: hàng đợi đơn, xác nhận (chọn shipper, kiểm tra qua `AccountQueryPort`), từ chối (lý do), hủy, đánh dấu FAILED (lý do), xem hóa đơn
- [ ] Phát `OrderConfirmed/Rejected/Cancelled/Shipping/Delivered/Returned/Failed`; cài `OrderFulfillmentPort` cho delivery
- [ ] `PurchaseVerifierPort`, `OrderStatsPort`
- [ ] Test: bảng chuyển trạng thái hợp lệ và không hợp lệ (không cần DB), đặt đơn hết hàng, hoàn tiền kho khi từ chối

### Phần 4: Dev 4 (`delivery`, `payment`, `dashboard`)
Cung cấp: `CashStatsPort`. Cần: sự kiện `Order*`, `OrderFulfillmentPort` (Dev 3), các `*StatsPort` (Dev 2, 3).

- [x] Delivery: tạo khi nghe `OrderConfirmed` (kèm shipperId, ảnh chụp địa chỉ, tiền COD); đóng khi nghe `OrderCancelled` (đơn đã xác nhận) và `OrderFailed`. Không cần nghe `OrderRejected`: đơn bị từ chối khi còn PENDING nên chưa có chuyến giao
- [x] Shipper: xem đơn được giao (chỉ của mình), nhận hàng đi giao, giao xong, khách trả (bắt buộc lý do); mỗi thao tác gọi `OrderFulfillmentPort` trong cùng giao dịch
- [x] Payment: tạo `PENDING` khi `OrderConfirmed`, `COLLECTED` khi `OrderDelivered`, `VOIDED` khi `OrderCancelled` (đã xác nhận)/`OrderReturned`/`OrderFailed`, `REMITTED` khi Sales xác nhận nhận tiền
- [x] `PaymentMethod` (Strategy) với `CashPaymentMethod`; `CashStatsPort` (tiền shipper chưa nộp)
- [x] Dashboard (Admin): doanh thu, đơn theo trạng thái, sách bán chạy, tồn thấp, số đầu sách, tiền chưa nộp, gọi qua các `StatsPort` (`OrderStatsPort`, `CashStatsPort`, `BookStatsPort`, `StockStatsPort`)
- [x] Test: shipper không xem được đơn của shipper khác, trả hàng không có lý do bị từ chối

Chi tiết API, mã lỗi, dữ liệu mẫu: `docs/DELIVERY_PAYMENT.md`.

### Mốc tích hợp
1. **Phần 1 xong xác thực:** mọi người có `CurrentUser` và role để kiểm quyền.
2. **Phần 1 và 2 xong cổng:** Dev 3 thay bản giả bằng cổng thật.
3. **Phần 3 xong sự kiện `Order*` và `OrderFulfillmentPort`:** Dev 4 nối vào, Dev 2 cài `release/commit/restock`, chạy thử luồng đặt đơn đến giao xong.
4. **Cuối cùng:** dashboard nối các `StatsPort`; chạy toàn bộ kịch bản ở mục 9.

### Quy tắc làm việc
- Mỗi người chỉ sửa package module của mình. Cần sửa module khác thì mở PR để chủ module duyệt (`CODEOWNERS`).
- Phụ thuộc chưa có thì viết `Fake…Port` trong `src/test` hoặc stub `@Profile("dev")`, bỏ đi khi module thật đã merge.
- Migration cố định **10 file**: `V0`..`V8` là schema của từng module (theo hướng FK), `V9__seed_data.sql` là dữ liệu mẫu. Không thêm file mới. Dự án chưa deploy nên đổi schema thì **sửa thẳng file của module mình** (chỉ chủ module sửa), rồi dựng lại DB dev: `docker compose down -v && docker compose up -d --build`. FK chéo module chỉ trỏ tới module có số phiên bản nhỏ hơn.
- Nhánh: `feature/<module>-<mô-tả>`; PR nhỏ, CI (`mvn verify` gồm Modulith và ArchUnit) phải xanh mới merge.
- Phần 3 nặng nhất nhưng chỉ một module. Phần 4 nhẹ hơn và dashboard làm cuối, nên Dev 4 có thể hỗ trợ Dev 3 giữa chừng.

## 9. Kịch bản kiểm thử toàn hệ thống
1. Khách đăng ký, đăng nhập, thêm sách vào giỏ, đặt đơn: đơn `PENDING`, tồn có sẵn giảm.
2. Hai khách cùng đặt cuốn cuối cùng: một đơn thành công, một báo hết hàng.
3. NVBH từ chối đơn có lý do: giữ chỗ được nhả.
4. NVBH xác nhận đơn, chọn shipper: tạo chuyến giao và khoản thu `PENDING`.
5. Shipper nhận hàng đi giao: đơn `SHIPPING`, kho ghi `SALE_OUT`.
6. Shipper giao xong: đơn `DELIVERED`, tiền `COLLECTED`; khách viết đánh giá, điểm trung bình sách đổi.
7. NVBH xác nhận nhận tiền: `REMITTED`.
8. Luồng khách không hài lòng: shipper ghi lý do, đơn `RETURNED`, kho nhập lại, tiền `VOIDED`.
9. Luồng NVBH đánh dấu `FAILED` có lý do: kho nhập lại, chuyến giao `FAILED`, tiền `VOIDED`.
10. NVBH ẩn một đánh giá vi phạm: điểm trung bình tính lại; Admin xem dashboard khớp số liệu.

## 10. Rủi ro
| Rủi ro | Cách giảm |
|---|---|
| Module dính nhau | Spring Modulith `verify()` và ArchUnit chạy trong CI |
| Vòng phụ thuộc qua sự kiện (listener cũng là phụ thuộc) | Phụ thuộc chỉ đi một chiều (mục 3); báo ngược bằng cổng của module trước |
| Tranh chấp tồn kho | Câu lệnh giữ chỗ nguyên tử + test nhiều luồng |
| Mất sự kiện khi lỗi | Event Publication Registry của Spring Modulith |
| Đổi hợp đồng giữa chừng làm vỡ người khác | Chốt hợp đồng tuần 0, đổi chữ ký phải báo cả nhóm |
| Phần 3 chậm kéo cả nhóm | Dùng bản giả để các phần khác không phải chờ; Dev 4 hỗ trợ |
