# Cập nhật DB dev sau khi `main` có V6, V7 (delivery, payment)

> Ngày 05/12/2026, `main` đã merge phần của Dev 4 (PR #4 đến #8). Hai file migration `V6__delivery.sql` và `V7__payment.sql` giờ tạo thêm 2 bảng: `delivery.deliveries` và `payment.cash_payments`.
> **Ai chạy backend từ `main` mới thì phải cập nhật DB dev trên máy mình một lần.** Chọn **một** trong hai cách dưới. Mất khoảng 1 phút.

## 1. Ai cần làm, khi nào biết là cần

| Bạn làm gì | Cần làm gì |
|---|---|
| Chạy backend (`mvn spring-boot:run`) từ `main` mới hoặc nhánh tách từ `main` mới | **Cập nhật DB** theo cách 1 hoặc cách 2 |
| Chỉ chạy test (`mvn test`, `mvn verify`) | Không cần: test dùng Testcontainers, tự dựng DB mới |
| Chỉ làm frontend | Chỉ cần `git pull`. Không có thư viện mới, không cần `npm install` lại |

Chưa cập nhật mà chạy backend thì app **không khởi động**, log có dòng:

```
Schema-validation: missing table [delivery.deliveries]
```

## 2. Vì sao DB không tự cập nhật

- Container `bookstore-db` chỉ chạy các file `V1..V9` **một lần**, lúc nó được tạo với ổ dữ liệu còn trống. DB của bạn được tạo khi V6, V7 mới chỉ có `CREATE SCHEMA`, nên chưa có bảng.
- Flyway của app đặt `baseline-version: 9`: coi như V1..V9 đã chạy rồi, nên **không** chạy lại V6, V7.
- `docker compose up -d --build` (không có `-v`) cũng **không** giúp được, vì ổ dữ liệu cũ vẫn còn nên Postgres không chạy lại script.

## 3. Cách 1 (khuyên dùng): thêm 2 bảng, GIỮ NGUYÊN dữ liệu

Chạy trong thư mục **backend** (`Bookstore_Online`), container `bookstore-db` đang chạy (`docker compose up -d` nếu đang tắt). Lệnh chạy được trên **PowerShell, cmd và Git Bash**:

```
docker cp src/main/resources/db/migration/V6__delivery.sql bookstore-db:/tmp/V6.sql
docker cp src/main/resources/db/migration/V7__payment.sql bookstore-db:/tmp/V7.sql
docker exec bookstore-db psql -U bookstore -d bookstore -v ON_ERROR_STOP=1 -1 -f /tmp/V6.sql -f /tmp/V7.sql
```

Kết quả đúng: có các dòng `CREATE TABLE`, `CREATE INDEX` và vài dòng `NOTICE: schema ... already exists, skipping`. Dòng `NOTICE` là bình thường.

Kiểm tra (phải ra 2 dòng `delivery.deliveries`, `payment.cash_payments`):

```
docker exec bookstore-db psql -U bookstore -d bookstore -c "select table_schema, table_name from information_schema.tables where table_schema in ('delivery','payment')"
```

Lưu ý:
- Lỡ chạy lần hai thì sẽ thấy `ERROR: relation "deliveries" already exists`. **Không sao**: cờ `-1` gộp tất cả thành một giao dịch, nên lần chạy sau bị hủy và không đổi gì. Bảng đã có từ lần đầu.
- Không dùng `docker exec -i ... < file.sql` trên PowerShell, vì PowerShell không hỗ trợ dấu `<`. Cách `docker cp` ở trên dùng được mọi nơi.
- Dùng PostgreSQL cài thẳng trên máy (không qua Docker): `psql -h localhost -U bookstore -d bookstore -v ON_ERROR_STOP=1 -1 -f src/main/resources/db/migration/V6__delivery.sql -f src/main/resources/db/migration/V7__payment.sql`.
- Dùng DBeaver/pgAdmin cũng được: mở 2 file trên, chạy V6 trước rồi V7.

## 4. Cách 2: xóa DB, dựng lại từ đầu (MẤT dữ liệu dev)

```
docker compose down -v
docker compose up -d --build
```

- `down -v` xóa container **và ổ dữ liệu**. `up -d --build` dựng lại image với các file SQL mới nhất rồi tạo DB trống, đủ bảng V1..V9.
- **Mất hết** dữ liệu dev trên máy bạn: tài khoản tự tạo thêm, hồ sơ, địa chỉ, giỏ hàng, đơn hàng, nhật ký. Chỉ ảnh hưởng máy bạn: mỗi người một DB riêng, không ai mất dữ liệu theo.
- **Tự có lại** khi chạy backend (profile `dev`): 4 tài khoản mẫu `admin@bookstore.vn / Admin@123`, `sales@bookstore.vn / Sales@123`, `shipper@bookstore.vn / Shipper@123`, `customer@bookstore.vn / Customer@123`. Sách và tồn kho hiện vẫn là dữ liệu giả trong bộ nhớ (cho tới khi catalog, inventory của Dev 2 merge), nên không mất gì ở phần này.
- Dùng cách này khi DB đang lộn xộn, muốn làm lại từ đầu, hoặc cách 1 báo lỗi khác với lưu ý ở mục 3.

## 5. Sau khi cập nhật

1. `mvn spring-boot:run`: log có `Started BookstoreApplication`, mở `http://localhost:8080/actuator/health` thấy `{"status":"UP"}`.
2. Muốn thử luồng mới (frontend `npm run dev`):
   - NVBH xác nhận đơn và chọn shipper.
   - Shipper vào **Đơn được giao**: Nhận hàng, rồi Giao xong hoặc Khách trả.
   - NVBH vào **Tiền COD**: xác nhận đã nhận tiền.
   - Admin vào **Tổng quan** (`/admin`).
   - Hiện chưa đặt đơn được trên giao diện khách vì trang sách (Dev 2) chưa xong. Muốn có đơn để thử thì đặt qua Swagger (`/swagger-ui.html`): `POST /api/cart/items`, rồi `POST /api/orders`.
3. Quy tắc, API, mã lỗi và cổng `payment.CashStatsPort`: xem `docs/DELIVERY_PAYMENT.md`.

Hai cách trên đã được thử trên DB dựng từ `main` cũ (trước V6, V7):
- Cách 1 thêm đủ 2 bảng, giữ dữ liệu cũ, app khởi động bình thường.
- Cách 2 tạo lại 4 tài khoản mẫu. Toàn bộ luồng COD chạy đúng trên app thật.
