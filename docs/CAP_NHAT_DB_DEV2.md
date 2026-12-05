# Cập nhật DB local cho phần Dev 2

Hướng dẫn này dành cho Dev đã có DB `bookstore` với các module khác, chẳng hạn Identity, Ordering, Delivery và Payment. Phần Dev 2 bổ sung **6 bảng Catalog, 3 bảng Inventory và 1 bảng Review**. Các lệnh bên dưới giữ dữ liệu hiện có và chỉ áp dụng cho DB dev local.

## 1. Chọn cách cập nhật theo trạng thái DB

| Trạng thái hiện tại | File cần chạy |
|---|---|
| Chưa có bảng nào của Catalog, Inventory và Review. Có thể đã tồn tại ba schema rỗng. | Chạy **V3 → V5 → V8** từ code Dev 2 mới nhất. |
| Một số module Dev 2 đã đủ bảng theo bản mới, các module còn lại chưa có bảng nào. | Chỉ chạy migration của module còn thiếu, theo thứ tự V3 → V5 → V8. Ví dụ Catalog và Inventory đã đủ thì chỉ chạy V8. |
| Catalog và Inventory đã có đủ bảng từ bản Dev 2 cũ, còn thiếu đồng thời ba cột `version` bên dưới, `restocked_at` và các ràng buộc mới. | Chạy **`DEV2_CAP_NHAT_SCHEMA.sql`** một lần. Nếu Review chưa có bảng thì chạy thêm V8 sau script này. |
| Cả 10 bảng và các cột, ràng buộc mới đã có. | Bỏ qua cập nhật. DB mới dựng từ V1–V9 hiện tại thuộc trường hợp này. |
| Một module có bảng tạo dở hoặc chỉ thiếu một phần cột, ràng buộc của bản cũ. | Gửi kết quả kiểm tra ở mục 2 cho Dev 2 để chọn SQL phù hợp với DB đó. Các file tạo bảng và script nâng cấp đều giả định schema ở một trạng thái xác định. |

Các file trong repo gồm [V3 Catalog](../src/main/resources/db/migration/V3__catalog.sql), [V5 Inventory](../src/main/resources/db/migration/V5__inventory.sql), [V8 Review](../src/main/resources/db/migration/V8__review.sql) và [script nâng cấp DB cũ](DEV2_CAP_NHAT_SCHEMA.sql). V3 và V5 hiện tại đã bao gồm các thay đổi trong script nâng cấp.

Docker chỉ chạy SQL khởi tạo khi volume PostgreSQL trống. Với DB Docker cũ dùng Flyway baseline V9, khởi động lại Backend hoặc build lại Docker vẫn giữ volume cũ, nên cần cập nhật thủ công theo hướng dẫn này. Nếu lịch sử Flyway ghi V3, V5 hoặc V8 là migration đã chạy thực tế và Backend báo lỗi checksum, gửi lịch sử cho Dev 2 để đối chiếu trước khi xử lý.

## 2. Kiểm tra trước khi cập nhật

Mở PowerShell trong thư mục **Backend** chứa `docker-compose.yml`. Dừng Backend local đang dùng DB này và giữ PostgreSQL chạy. Tên container, database và user bên dưới theo cấu hình repo. Thay các giá trị tương ứng nếu máy bạn dùng tên khác.

```powershell
docker compose up -d postgres

$dev2Tables = @'
SELECT schema_name, table_name,
       to_regclass(schema_name || '.' || table_name) IS NOT NULL AS exists_in_db
FROM (VALUES
    ('identity', 'accounts'),
    ('ordering', 'orders'),
    ('ordering', 'order_items'),
    ('catalog', 'authors'),
    ('catalog', 'publishers'),
    ('catalog', 'categories'),
    ('catalog', 'books'),
    ('catalog', 'book_authors'),
    ('catalog', 'book_categories'),
    ('inventory', 'stock_items'),
    ('inventory', 'stock_reservations'),
    ('inventory', 'stock_movements'),
    ('review', 'reviews')
) AS expected(schema_name, table_name)
ORDER BY schema_name, table_name;
'@
docker exec bookstore-db psql -X -U bookstore -d bookstore -v ON_ERROR_STOP=1 -c $dev2Tables
```

`t` là đã có, `f` là chưa có. Để chạy V5 và V8, cần có sẵn `identity.accounts`, `ordering.orders` và `ordering.order_items` như danh sách trên. V3 tạo `catalog.books` mà cả V5 và V8 cần.

Nếu Catalog hoặc Inventory đã có bảng, kiểm tra thêm các cột và ràng buộc:

```powershell
$dev2Shape = @'
SELECT table_schema, table_name, column_name
FROM information_schema.columns
WHERE (table_schema = 'catalog' AND table_name IN ('authors', 'publishers', 'categories') AND column_name = 'version')
   OR (table_schema = 'inventory' AND table_name = 'stock_reservations' AND column_name = 'restocked_at')
ORDER BY table_schema, table_name;

SELECT conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conrelid IN (to_regclass('catalog.categories'), to_regclass('inventory.stock_reservations'),
                   to_regclass('inventory.stock_movements'))
AND conname IN ('ck_categories_parent_self', 'ck_stock_reservations_restocked', 'ck_stock_movements_type')
ORDER BY conname;
'@
docker exec bookstore-db psql -X -U bookstore -d bookstore -v ON_ERROR_STOP=1 -c $dev2Shape
```

Bản mới có **4 dòng cột** và cả **3 ràng buộc**. Ràng buộc `ck_stock_movements_type` của bản mới có `MANUAL_OUT`, `ADJUST_IN` và `ADJUST_OUT`.

## 3. Trường hợp chính. DB đã có phần Dev khác và thiếu cả ba phần Dev 2

Chạy từ thư mục Backend đã có code Dev 2 mới nhất. Chạy thành công cả ba lệnh `docker cp` rồi mới chạy lệnh `psql`.

```powershell
docker cp src/main/resources/db/migration/V3__catalog.sql bookstore-db:/tmp/dev2-v3-catalog.sql
docker cp src/main/resources/db/migration/V5__inventory.sql bookstore-db:/tmp/dev2-v5-inventory.sql
docker cp src/main/resources/db/migration/V8__review.sql bookstore-db:/tmp/dev2-v8-review.sql

docker exec bookstore-db psql -X -U bookstore -d bookstore -v ON_ERROR_STOP=1 -1 -f /tmp/dev2-v3-catalog.sql -f /tmp/dev2-v5-inventory.sql -f /tmp/dev2-v8-review.sql
```

`-1` gộp các file vào một giao dịch. Nếu một file báo lỗi, `ON_ERROR_STOP=1` dừng và PostgreSQL rollback phần vừa chạy trong lệnh đó. Dòng `NOTICE: schema ... already exists, skipping` là bình thường nếu schema đã tồn tại nhưng còn rỗng. Nếu gặp lỗi `relation ... already exists`, quay lại mục 2 để xác định file nào đã được áp dụng.

Nếu chỉ thiếu một module, giữ lại đúng tham số `-f` của module đó. Ví dụ chỉ thiếu Review:

```powershell
docker cp src/main/resources/db/migration/V8__review.sql bookstore-db:/tmp/dev2-v8-review.sql
docker exec bookstore-db psql -X -U bookstore -d bookstore -v ON_ERROR_STOP=1 -1 -f /tmp/dev2-v8-review.sql
```

## 4. Trường hợp riêng. DB đã tạo Catalog và Inventory theo bản Dev 2 cũ

Sau khi đối chiếu đúng trạng thái cũ ở mục 1 và 2, chạy:

```powershell
docker cp docs/DEV2_CAP_NHAT_SCHEMA.sql bookstore-db:/tmp/dev2-upgrade.sql
docker exec bookstore-db psql -X -U bookstore -d bookstore -v ON_ERROR_STOP=1 -1 -f /tmp/dev2-upgrade.sql
```

Nếu cần tạo thêm Review trong cùng giao dịch, chép V8 vào container rồi thêm `-f /tmp/dev2-v8-review.sql` sau `-f /tmp/dev2-upgrade.sql`. Nếu script báo có biến động `ADJUST` cũ hoặc dòng `RETURN_IN` không khớp, gửi lỗi cho Dev 2 để đối soát dữ liệu. Giao dịch đó sẽ rollback.

## 5. Xác nhận sau khi chạy

1. Chạy lại hai lệnh kiểm tra ở mục 2. Cả 10 bảng Dev 2 phải hiện `t`. Phần cấu trúc phải có 4 dòng cột và 3 ràng buộc theo mô tả.
2. Khởi động Backend bằng `mvn spring-boot:run` hoặc cấu hình IDE của nhóm. Kiểm tra `GET http://localhost:8080/actuator/health` trả trạng thái `UP`.
3. Thử `GET http://localhost:8080/api/books` và mở màn Catalog, Inventory hoặc Review. Danh sách có thể rỗng nếu DB chưa có dữ liệu Dev 2.

Việc bật hai khóa ngoại của V4 và chuyển Ordering khỏi `fake-ports` thuộc Giai đoạn 6. Hai việc đó có thể phối hợp riêng sau khi hoàn tất cập nhật DB. Xem [checklist tích hợp](CHECKLIST_DEV2.md#6-tích-hợp-với-dev-1-dev-3-và-dev-4).
