# Checklist triển khai Dev 2

Phạm vi gồm database, Backend và Frontend của **Catalog**, **Inventory** và **Review**. Các giai đoạn 1–5 đã qua kiểm thử. Công việc phối hợp với các Dev khác nằm ở Giai đoạn 6.

## Cách theo dõi

- `[ ]` là việc còn mở hoặc đang chờ tích hợp. Đổi thành `[x]` khi đã kiểm tra tiêu chí của mục đó. Ghi ngắn kết quả hoặc tên test bên cạnh mục đã hoàn thành.
- Với một chức năng có UI, kiểm tra API, giao diện dùng dữ liệu thật, quyền truy cập và các trạng thái tải, lỗi, rỗng trước khi nghiệm thu. Có thể làm UI ngay sau khi API tương ứng ổn định.
- Trước mỗi giai đoạn, rà lại source, nêu các file dự kiến và các quyết định cần chốt để người phụ trách xác nhận. Khi hoàn thành, chạy kiểm tra rồi cập nhật checklist. Chờ yêu cầu trước khi chuyển giai đoạn, commit hoặc push.
- Giữ ranh giới module, chữ ký cổng và quyền sở hữu file theo quy ước repo. Thay đổi phần của Dev khác đi qua thống nhất với chủ module.

Nguồn đối chiếu: [Backend CLAUDE.md](../CLAUDE.md), [thiết kế và phân công](TONG_HOP.md), [DBML](bookstore.dbml), [Ordering](ORDERING.md), [Delivery và Payment](DELIVERY_PAYMENT.md). Frontend theo `Bookstore_Online_fe/CLAUDE.md` và `Bookstore_Online_fe/docs/UI_THEME.md`.

## 1. Database và thiết kế

- [x] Viết SQL tạo đủ 10 bảng trong [V2 Catalog](../src/main/resources/db/migration/V2__catalog.sql), [V4 Inventory](../src/main/resources/db/migration/V4__inventory.sql) và [V7 Review](../src/main/resources/db/migration/V7__review.sql).
- [x] Chốt aggregate root và optimistic locking. `Book`, `Author`, `Publisher`, `Category`, `StockItem` và `Review` có `version int NOT NULL DEFAULT 0`. Hai bảng liên kết Catalog, lượt giữ chỗ và sổ biến động dùng ràng buộc và giao dịch tương ứng.
- [x] Chốt xuất thủ công và điều chỉnh kho. `MANUAL_OUT`, `ADJUST_IN`, `ADJUST_OUT` thay cho cách ghi `ADJUST` chưa rõ chiều. `quantity` luôn dương; `SALE_OUT` dành cho chốt xuất theo đơn.
- [x] Chốt cách chống hoàn kho lặp. V4 có `restocked_at` cho lượt giữ chỗ `COMMITTED`. Đã thử mẫu cập nhật có điều kiện với hai giao dịch đồng thời và thử rollback dấu hoàn, số tồn và dòng sổ. Việc nối mẫu này vào `StockReservationPort` nằm ở Giai đoạn 3.
- [x] Rà soát PK, FK `ON DELETE RESTRICT`, unique, check, index và kiểu dữ liệu. SQL ngăn danh mục chọn chính nó làm cha. DBML đã khớp tên bảng, cột và FK, gồm `version` và unique `(order_id, book_id)`.
- [x] Kiểm thử Flyway `migrate` và `validate` đủ V0–V8 trên PostgreSQL 16.16 trống. Các ca ràng buộc Catalog, Inventory và Review đều qua.
- [x] Chuẩn bị và thử script nâng cấp DB dev (đã bỏ ngày 05/12/2026, nay dựng lại DB, xem mục dưới) trên DB test baseline V8. Dữ liệu cũ được giữ. Lượt hoàn khớp với sổ cũ nhận lại thời điểm hoàn. Dữ liệu `ADJUST` mơ hồ hoặc `RETURN_IN` trùng làm giao dịch rollback. Sau nâng cấp, cấu trúc bảng, ràng buộc và index Dev 2 khớp DB tạo mới.

### Quyết định bàn giao Backend

- Khi hoàn kho, đánh dấu bằng điều kiện `status = 'COMMITTED' AND restocked_at IS NULL`. Chỉ cộng tồn và ghi `RETURN_IN` cho lượt vừa đánh dấu. Phần ghi giữ cùng giao dịch với Ordering và cập nhật `stock_items.version` nhất quán với JPA.
- V7 giữ unique theo dòng đơn, điểm 1–5 và thông tin ẩn bắt buộc. Khi hiện lại, Backend xóa `hidden_*` và lưu lý do cùng người thao tác qua `AuditLogger`. Điểm sách tính trên review `VISIBLE`.
- Quy tắc danh mục nhiều cấp vẫn cần kiểm tra chu trình trong Catalog Backend. Hai FK từ Ordering sang sách sẽ phối hợp với Dev 3 ở Giai đoạn 6.

### Cập nhật DB local

Dự án chưa deploy và cố định 10 file migration (V0..V8 schema, V9 dữ liệu mẫu), nên đổi schema thì sửa thẳng file V rồi dựng lại DB dev, không viết script nâng cấp (script nâng cấp cũ đã bỏ, ngày 05/12/2026):

```
docker compose down -v && docker compose up -d --build
```

## 2. Catalog

### Backend

- [x] Tạo domain, use case, persistence adapter và API quản lý sách, tác giả, NXB và danh mục. Test API kiểm tra tạo/sửa, ẩn/hiện sách và xóa danh mục, tác giả, NXB chưa được sử dụng.
- [x] Hoàn thiện `GET /api/books` và `GET /api/books/{slug}`. Danh sách sắp sách mới trước, tìm theo tên sách, tác giả hoặc ISBN, lọc danh mục và khoảng giá, phân trang từ 0. Test xác nhận sách ẩn không hiện công khai.
- [x] Cài adapter PostgreSQL cho `BookQueryPort.findByIds` và `exists`. Test xác nhận sách ẩn trả `active=false` và ID thiếu vắng trong kết quả. Profile `fake-ports` vẫn cấp adapter giả cho Ordering đến Giai đoạn 6.
- [x] Chạy unit test, kiểm tra API trên PostgreSQL 16.16 qua Docker Testcontainers, Spring Modulith và ArchUnit. Ca kiểm tra gồm trùng ISBN/slug, vòng lặp danh mục cha/con, chặn xóa bản ghi đang được tham chiếu và phân quyền.

### Frontend

- [x] Hoàn thiện trang chủ với mục sách mới, trang danh sách, tìm kiếm, lọc cơ bản và phân trang. Chrome kiểm tra mục sách mới và tìm theo ISBN trên API thật. Mục sách bán chạy nằm ở Giai đoạn 6.
- [x] Hoàn thiện chi tiết sách theo slug, bìa, giá và điểm đánh giá. Chrome kiểm tra sách thật và trạng thái không tìm thấy khi sách bị ẩn. Nối tồn và `AddToCartButton` ở Giai đoạn 5.
- [x] Hoàn thiện `/staff/books`, form thêm/sửa dùng chung, thao tác ẩn/hiện và giao diện quản lý tác giả, NXB, danh mục. Chrome kiểm tra Guest bị chuyển sang đăng nhập, Admin tạo tác giả và sách, rồi ẩn sách.
- [x] Chạy `npm run lint` và `npm run build`. Cả hai thành công.

Kết quả kiểm thử Catalog gồm **11 ca qua**, trong đó có một ca Chrome chạy từ bộ kiểm thử tạm. Test Backend dùng database riêng. Bản server và DB local phục vụ phát triển chưa được cập nhật trong lượt kiểm thử này.

## 3. Inventory

### Backend

- [x] Tạo domain, use case và adapter PostgreSQL. `GET /api/staff/inventory/{bookId}` trả `onHand`, `reserved`, `available`. `GET /api/staff/inventory/{bookId}/movements` trả lịch sử có phân trang.
- [x] `POST /api/staff/inventory/{bookId}/movements` hỗ trợ nhập, xuất thủ công, điều chỉnh tăng/giảm và ghi người thực hiện. Test xác nhận xuất thủ công giữ nguyên lượng đã đặt.
- [x] Cài `availableQuantities`, `reserve`, `release`, `commit` và `restock` theo hợp đồng hiện tại. Bốn thao tác ghi theo đơn tham gia giao dịch bên gọi bằng `MANDATORY`. Câu SQL cập nhật tồn có điều kiện và tăng `version`.
- [x] Kiểm thử trên PostgreSQL 16.16. Hai giao dịch tranh cuốn cuối chỉ một thành công. Thiếu tồn ở một dòng rollback toàn bộ. Nhả và chốt xuất có thể gọi lại an toàn. Hai giao dịch hoàn đồng thời chỉ cộng tồn và ghi sổ một lần, rollback khôi phục cả dấu hoàn và số tồn.

### Frontend

- [x] Hoàn thiện `/staff/inventory` cho Admin và nhân viên bán hàng. Chrome xác nhận Guest bị chuyển sang đăng nhập và nhân viên tìm được sách qua API Catalog.
- [x] Hiển thị tồn thực tế, số đang giữ, số có thể bán và lịch sử. Nối form nhập, xuất và điều chỉnh với API thật. Chrome kiểm tra nhập 6, xuất 2 và thấy tồn còn 4 cùng dòng lịch sử. Lint và build đều qua.

Kết quả gồm **14 ca Backend** cho Inventory, Catalog và kiến trúc, cộng **1 ca Chrome** trên môi trường tạm. Adapter thật sẵn sàng cho Giai đoạn 6. Ordering hiện vẫn dùng `fake-ports` theo cấu hình của nhóm.

## 4. Review

### Backend

- [x] Tạo domain, use case và persistence adapter cho tạo, sửa, đọc theo sách và kiểm duyệt trên bảng V7 hiện tại. JPA dùng `version` để tránh ghi đè khi sửa cùng bản ghi.
- [x] Xác thực khách từ `CurrentUser` và lấy sách từ `PurchaseVerifierPort.findDeliveredLine`. Chỉ khách sở hữu dòng đơn đã giao được đánh giá, mỗi dòng một lần. Chỉ chủ đánh giá được sửa.
- [x] Công khai đánh giá `VISIBLE`. Admin và nhân viên bán hàng xem, lọc, ẩn hoặc hiện lại kèm lý do và người thao tác. Khi hiện lại, dọn các trường `hidden_*` và ghi nhật ký lý do. Chủ đánh giá vẫn có thể sửa nội dung đã ẩn, giữ nguyên trạng thái kiểm duyệt.
- [x] Kiểm thử đơn chưa giao, dòng đơn của khách khác, đánh giá trùng, hai request tạo đồng thời, điểm ngoài 1–5 và điểm thập phân, sửa trái quyền, phân quyền và kiểm duyệt. **17 ca Backend** qua, gồm Review, Catalog, Inventory, Spring Modulith và ArchUnit.

### Frontend

- [x] Hoàn thiện danh sách đánh giá công khai ở trang sách và màn kiểm duyệt `/staff/reviews`. Chrome kiểm tra ở chiều rộng 375 px và xác nhận khách thấy đúng đánh giá sau khi nhân viên ẩn, lọc và hiện lại. Lint và build qua.
- [x] Làm form viết/sửa đánh giá nhận `orderLineId` từ dòng đơn. Chrome kiểm tra tạo và sửa qua API thật bằng màn thử tạm. Component sẵn sàng để Dev 3 gắn vào route chi tiết đơn.

### Hợp đồng bàn giao

| Người dùng | API | Dữ liệu và kết quả |
|---|---|---|
| Guest | `GET /api/reviews?bookId=<UUID>&page=0&size=10` | Trang đánh giá `VISIBLE` gồm `id`, `rating`, `comment`, `createdAt`. |
| Customer | `GET /api/account/reviews/order-items/{orderLineId}` | `200` với `id`, `rating`, `comment`, `status` nếu đã có. `204` nếu dòng đủ điều kiện và chưa có đánh giá. `422 REVIEW_LINE_NOT_ELIGIBLE` nếu dòng chưa giao hoặc thuộc khách khác. |
| Customer | `POST` / `PUT /api/account/reviews/order-items/{orderLineId}` | Body `{ rating: number, comment: string \| null }`. Điểm là số nguyên từ 1 đến 5. Tạo trả `201`, sửa trả `204`, tạo trùng trả `409`. |
| Admin / Sales Staff | `GET /api/staff/reviews?status=VISIBLE` | Phân trang. Tham số `status` nhận `VISIBLE` hoặc `HIDDEN`, bỏ tham số để xem tất cả. |
| Admin / Sales Staff | `PUT /api/staff/reviews/{id}/hide` hoặc `/show` | Body `{ reason: string }` có từ 1 đến 500 ký tự. Trả `204`. Nhật ký lưu `REVIEW_HIDDEN` / `REVIEW_SHOWN` cùng lý do và ID người thao tác. |

- Dev 3 import `OrderLineReviewForm` từ `@/shared/review/OrderLineReviewForm`, truyền `orderLineId={item.id}` cho từng dòng của đơn `DELIVERED`. Việc gắn vào màn chi tiết đơn ở Giai đoạn 6.
- Kiểm thử Review dùng adapter Ordering thật và dòng đơn chứa UUID sách thật. Đơn tạo với sách giả của `fake-ports` có thể chứa UUID không tồn tại trong `catalog.books` nên không thỏa khóa ngoại của Review. Luồng đặt đơn đến đánh giá dùng dữ liệu thật ở Giai đoạn 6.

## 5. Tích hợp Catalog, Inventory và Review

- [x] Nối Inventory với Catalog qua cổng công khai và UUID sách.
- [x] Ghép số có thể bán vào danh sách và chi tiết sách. Kiểm thử lọc còn hàng trước phân trang, gồm sách hết tồn, đã giữ hết và đã ẩn.
- [x] Gắn `AddToCartButton` với UUID sách và trạng thái hết hàng. Chrome xác nhận nút bị khóa khi hết hàng và đưa Guest tới đăng nhập khi sách còn hàng. Kiểm thử thao tác ghi giỏ với dữ liệu thật ở Giai đoạn 6.
- [x] Chốt `BookRatingPort` theo chiều `Review → Catalog` để đồng bộ điểm.
- [x] Đồng bộ `rating_avg` và `rating_count` khi tạo, sửa, ẩn hoặc hiện review. Chỉ tính review `VISIBLE`. Đã kiểm thử hai lượt đánh giá đồng thời trên cùng sách và đối soát dữ liệu có từ Giai đoạn 4.

### Hợp đồng tích hợp

- `GET /api/books` và `GET /api/books/{slug}` bổ sung `availableQuantity`. `GET /api/books?inStock=true` chỉ trả sách đang bán có `onHand - reserved > 0`. Inventory đọc tồn thật rồi chuyển điều kiện UUID qua `PublicBookQueryPort` để Catalog lọc trước phân trang. Sách chưa có dòng tồn trả số lượng 0.
- Review gọi `BookRatingPort.lockBook(UUID)` trước khi lưu đánh giá và gọi `updateRating(UUID, BigDecimal, int)` trong cùng giao dịch. Điểm trung bình làm tròn một chữ số thập phân và chỉ tính đánh giá `VISIBLE`. Khi khởi động, Backend đối soát sách đã có đánh giá từ trước và chỉ ghi lại điểm nếu kết quả thay đổi.
- Đồng bộ điểm dùng cổng Catalog. Chưa có bên nào trong source hiện tại dùng sự kiện `ReviewPublished` hoặc `ReviewHidden`. Khi có bên cần sự kiện, kiểm tra lại chiều phụ thuộc Spring Modulith trước khi thêm.
- Frontend dùng `AddToCartButton` hiện có của Ordering. Kiểm thử giỏ hàng bằng sách và tồn thật thực hiện ở Giai đoạn 6 sau khi chuyển adapter.
- **Kiểm thử:** 20 ca Backend qua trên PostgreSQL tạm, gồm ArchUnit và Spring Modulith. Lint và build Frontend qua. Ca Chrome 375 px kiểm tra bộ lọc còn hàng, nút thêm giỏ và điểm sách cập nhật sau kiểm duyệt.

## 6. Tích hợp với Dev 1, Dev 3 và Dev 4

- [x] **Dev 1 và Dev 3.** Chuẩn bị fixture sách/kho thật, chuyển adapter sách/kho sang PostgreSQL và dọn cấu hình `fake-ports`. Kiểm tra quyền chung nếu có thêm đường dẫn công khai. *(Dev 3: xóa `ordering/infrastructure/fake` và `@Profile("!fake-ports")`; fixture test `IntegrationTestBase.createBookInStock`/`hideBook`; dữ liệu mẫu 100 sách + kho trong `V9__seed_data.sql`. Không thêm đường dẫn công khai mới: `/api/books/best-sellers` nằm dưới `GET /api/books/**`.)*
- [x] **Dev 3.** Cập nhật fixture Ordering, phối hợp bật hai FK sách trong V3 và kiểm thử giỏ hàng, đặt đơn, từ chối và hủy đơn bằng dữ liệu thật. *(`fk_cart_items_book`, `fk_order_items_book` trong V3; `OrderingFlowIntegrationTest` kiểm tra giữ/nhả/xuất kho, sách ẩn và thiếu tồn trên sách thật.)*
- [x] **Dev 3.** Gắn form Review vào từng dòng đơn `DELIVERED`. Chốt cách đưa kết quả `OrderStatsPort.bestSellers` ra API công khai và nối mục sách bán chạy trên trang chủ. *(Ordering mở `GET /api/books/best-sellers?limit&days`, ghép tên/slug/bìa/giá qua `BookQueryPort` và tồn qua `StockReservationPort`, bỏ sách ẩn; xem `ORDERING.md`. FE: `OrderReviews` ở chi tiết đơn, mục "Sách bán chạy" ở trang chủ.)*
- [x] **Dev 4.** Chốt chữ ký `BookStatsPort`, `StockStatsPort`, cách đếm đầu sách và tiêu chí tồn thấp. Cài hai cổng ở Dev 2 rồi cùng Dev 4 nối dashboard. *(Dev 4 cài, Dev 2 đồng ý: `catalog.BookStatsPort` (`countByStatus` luôn đủ ACTIVE/HIDDEN, `activeBookIds`) cài bằng JPA `JpaBookStatsPort`; `inventory.StockStatsPort.lowStock(bookIds, threshold)` → `LowStockItem(bookId, onHand, reserved, available)`, cài bằng JDBC `JdbcStockStatsPort`. Tồn thấp: sách đang bán có `onHand - reserved <= ngưỡng` (mặc định 5), sách chưa có dòng tồn tính là 0, ít nhất trước. Chỉ thêm file mới, không đổi code có sẵn. Test: `DashboardStockIntegrationTest`; xem `DELIVERY_PAYMENT.md`.)*
- [x] **Dev 4.** Cập nhật fixture COD *(Dev 3 đã chuyển `CodIntegrationTestBase` sang sách thật 5 cuốn/đơn, test delivery/payment/dashboard vẫn xanh; Dev 4 xác nhận và thêm kiểm tra tồn)*. Thử shipper nhận hàng để chốt xuất, giao xong để khách đánh giá và ghi nhận khách trả để hoàn kho. Thử riêng ca nhân viên bán hàng đánh dấu giao thất bại và kiểm tra tồn đã được hoàn. *(`CodFulfillmentFlowIntegrationTest` kiểm tra tồn qua API kho ở mọi bước: xác nhận 5/1, nhận hàng 4/0, giao xong 4/0 và khách đánh giá được (trước đó bị từ chối), khách trả 5/0, NVBH đánh dấu thất bại 5/0, hủy sau xác nhận 5/0.)*

## 7. Nghiệm thu và chuẩn bị PR

- [ ] Chạy `mvn verify`, gồm unit test, integration test, Spring Modulith và ArchUnit.
- [ ] Chạy `npm run build` và `npm run lint` ở Frontend.
- [ ] Kiểm tra Guest, Customer, Admin, nhân viên bán hàng và Shipper theo quyền tương ứng.
- [ ] Kiểm tra dữ liệu thật và các trạng thái tải, lỗi, rỗng, validation. Thử giao diện ở chế độ sáng/tối, chiều rộng khoảng 375px và thao tác bàn phím.
- [ ] Kiểm thử luồng xem sách → giỏ hàng → đặt đơn → giữ kho → giao hàng → đánh giá. Thử riêng nhánh từ chối, hủy và trả hàng.
- [ ] Rà phạm vi file thay đổi. Cập nhật DBML, tài liệu API và hợp đồng bàn giao. Ghi rõ kết quả đã kiểm tra, phần còn chờ tích hợp và Dev cần phối hợp.
