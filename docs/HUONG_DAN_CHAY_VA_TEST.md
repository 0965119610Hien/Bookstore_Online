# Hướng dẫn cài đặt từ đầu, chạy và test (phần Dev 1)

Áp dụng cho Windows 11 + PowerShell. Không cần cài Maven (dự án có `mvnw`).
Đường dẫn trong file này: `Be` = `E:\KTPM\Bookstore_Online\Be`, `Fe` = `E:\KTPM\Bookstore_Online\Fe\Bookstore_Online_fe`.

---

## 1. Cài công cụ (làm một lần)

| Công cụ | Phiên bản | Kiểm tra |
|---|---|---|
| JDK | 21 | `java -version` phải ghi `21` |
| Node.js | 22 trở lên | `node -v` |
| Docker Desktop | bản mới, **đang bật** | `docker info` không báo lỗi |

Máy có nhiều JDK (vd 17 và 21) thì đặt JDK 21 cho cửa sổ PowerShell hiện tại:
```powershell
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```
Maven: **không cài**, luôn dùng `.\mvnw.cmd` thay cho `mvn` (lần đầu nó tự tải Maven 3.9.9).

---

## 2. Dựng cơ sở dữ liệu

```powershell
cd E:\KTPM\Bookstore_Online\Be
docker compose down -v          # xóa DB cũ nếu có (bỏ qua nếu làm lần đầu)
docker compose up -d --build    # build Dockerfile.db, chạy V0..V8 tạo bảng, V9 nạp dữ liệu mẫu
docker ps                       # thấy bookstore-db, cổng 5432
```

**Cổng 5432 bị chiếm** (máy có PostgreSQL cài sẵn, lỗi hay gặp: `password authentication failed for user "bookstore"`). Kiểm tra: `Get-NetTCPConnection -LocalPort 5432 -State Listen`. Cách xử lý là chạy DB Docker ở cổng khác và trỏ backend tới đó:
```powershell
$env:DB_PORT = "5433"
docker compose up -d --build
$env:DB_URL = "jdbc:postgresql://localhost:5433/bookstore"   # đặt trong cùng cửa sổ sẽ chạy backend
```
Hai biến `DB_PORT`, `DB_URL` chỉ có hiệu lực trong cửa sổ PowerShell đang mở; mở cửa sổ mới phải đặt lại.

---

## 3. Chạy toàn bộ test tự động của backend

```powershell
cd E:\KTPM\Bookstore_Online\Be
.\mvnw.cmd -B verify
```
- Cần Docker Desktop đang bật (test tích hợp tự dựng một Postgres tạm bằng Testcontainers, không đụng DB ở mục 2).
- Kết quả đúng: `Tests run: 134, Failures: 0, Errors: 0, Skipped: 0` và `BUILD SUCCESS`. Lần đầu mất vài phút vì tải thư viện.
- Gồm: test đơn vị (domain, use case, JWT, xử lý lỗi), test tích hợp API (auth, profile, cổng `AccountQueryPort`, seed dev), `ModularityTests` (ranh giới module) và `LayerRulesTest` (ArchUnit).
- Chạy riêng một lớp: `.\mvnw.cmd -B test '-Dtest=AccountAdminServiceTest'`.
- Báo cáo chi tiết: thư mục `Be\target\surefire-reports`.

Kiểm tra giao diện trước khi mở PR:
```powershell
cd E:\KTPM\Bookstore_Online\Fe\Bookstore_Online_fe
npm install
npm run build
npm run lint
```
Cả hai lệnh phải qua, không có lỗi.

---

## 4. Chạy ứng dụng để test tay

Mở **hai** cửa sổ PowerShell.

Cửa sổ 1, backend (profile `dev` tự tạo 4 tài khoản mẫu):
```powershell
cd E:\KTPM\Bookstore_Online\Be
# nếu DB ở cổng 5433: đặt $env:DB_URL như mục 2
.\mvnw.cmd spring-boot:run
```
Đợi đến khi log có `Started BookstoreApplication`. Kiểm tra: http://localhost:8080/swagger-ui.html mở được.

Cửa sổ 2, frontend:
```powershell
cd E:\KTPM\Bookstore_Online\Fe\Bookstore_Online_fe
npm install        # lần đầu
npm run dev
```
Mở http://localhost:5173.

Tài khoản mẫu:

| Vai trò | Email | Mật khẩu | Vào trang |
|---|---|---|---|
| Quản trị | admin@bookstore.vn | Admin@123 | `/admin` |
| Nhân viên bán hàng | sales@bookstore.vn | Sales@123 | `/staff/orders` |
| Shipper | shipper@bookstore.vn | Shipper@123 | `/shipper/deliveries` |
| Khách hàng | customer@bookstore.vn | Customer@123 | `/` |

Dừng: bấm `Ctrl+C` ở mỗi cửa sổ; tắt DB bằng `docker compose stop`.

---

## 5. Test tay giao diện (đánh dấu từng dòng)

Mỗi dòng ghi thao tác và kết quả mong đợi.

### A. Đăng nhập `/login`
- [ ] Sai mật khẩu: ở lại trang, hiện "Sai email hoặc mật khẩu".
- [ ] Customer đăng nhập: về `/`. Admin về `/admin`. Sales về `/staff/orders`. Shipper về `/shipper/deliveries`.
- [ ] Chưa đăng nhập mà vào `/account/profile`: bị chuyển sang `/login?redirect=…`; đăng nhập xong quay lại đúng trang đó.
- [ ] Đã đăng nhập mà vào `/login` hoặc `/register`: bị chuyển đi.
- [ ] Customer vào `/admin/accounts`: sang `/403`.
- [ ] Bấm "Đăng xuất": nút biến mất, vào lại profile phải đăng nhập.
- [ ] F5 trên `/account/profile` và `/admin/accounts`: vẫn ở nguyên trang, không văng ra.
- [ ] Tài khoản bị khóa đăng nhập: báo "Tài khoản đã bị khóa".

### B. Đăng ký `/register`
- [ ] Mật khẩu `abcdefgh` (không có số): lỗi ở ô mật khẩu.
- [ ] Mật khẩu dưới 8 ký tự: bị chặn.
- [ ] Email đã có (`customer@bookstore.vn`): "Email này đã được đăng ký" ở ô email.
- [ ] Email sai định dạng: bị chặn trên form.
- [ ] Họ tên để trống: bị chặn.
- [ ] Hợp lệ (vd `moi1@test.vn`, `matkhau123`): tự đăng nhập, về `/`; vào profile thấy đúng họ tên, địa chỉ trống.

### C. Hồ sơ `/account/profile`
- [ ] SĐT `abc123`: lỗi ở ô SĐT. `0912345678`: lưu được.
- [ ] Ngày sinh ở tương lai: bị từ chối. `2000-05-20`: lưu được.
- [ ] Lưu xong F5: giá trị vẫn còn.
- [ ] Đổi họ tên: tên trên header cũng đổi.

### D. Sổ địa chỉ
- [ ] Chưa có địa chỉ: hiện "Chưa có địa chỉ nhận hàng".
- [ ] Thêm với SĐT người nhận `123`: hộp thoại còn mở, báo lỗi ở ô SĐT. Sửa thành `0901234567`: lưu được.
- [ ] Địa chỉ đầu tiên tự là "Mặc định".
- [ ] Thêm địa chỉ thứ hai: vẫn chỉ một "Mặc định".
- [ ] "Đặt làm mặc định": nhãn chuyển sang địa chỉ kia, vẫn chỉ một mặc định.
- [ ] Sửa địa chỉ: dữ liệu đổi.
- [ ] Xóa: hiện hộp xác nhận. "Hủy bỏ" thì giữ nguyên; "Xóa địa chỉ" thì mất.
- [ ] Xóa địa chỉ mặc định khi còn địa chỉ khác: địa chỉ khác tự thành mặc định.
- [ ] Thêm đến 10 địa chỉ: nút "Thêm địa chỉ" bị khóa, hiện "10 / 10 địa chỉ".

### E. Quản trị tài khoản `/admin/accounts` (đăng nhập admin)
- [ ] Có phân trang; dòng của chính admin ghi "Tài khoản của bạn" và không có nút.
- [ ] Tìm theo email: URL có `?q=`, đúng số dòng. Tìm chuỗi không tồn tại: "Không có tài khoản phù hợp" + nút "Xóa bộ lọc".
- [ ] Lọc theo vai trò, theo trạng thái; sửa URL bậy (`?role=BOSS&page=-3&status=xx`): trang không vỡ.
- [ ] Tạo tài khoản trùng email: lỗi ở ô email, hộp thoại còn mở.
- [ ] Tạo tài khoản mật khẩu yếu: lỗi ở ô mật khẩu.
- [ ] Tạo hợp lệ (vai trò mặc định Nhân viên bán hàng): hộp thoại đóng, dòng mới hiện ở đầu danh sách.
- [ ] Khóa: hộp xác nhận có ô "Lý do khóa". Để trống bấm xác nhận: "Vui lòng nhập lý do", chưa khóa.
- [ ] Khóa có lý do: dòng thành "Đã khóa", nút thành "Mở khóa".
- [ ] Mở cửa sổ ẩn danh, đăng nhập bằng tài khoản vừa khóa: bị từ chối.
- [ ] Mở khóa: về "Hoạt động", đăng nhập lại được.
- [ ] Đổi vai trò: danh sách không chứa vai trò hiện tại.
- [ ] Phiên đang mở bị buộc đăng nhập lại: mở cửa sổ ẩn danh, đăng nhập bằng tài khoản nhân viên mới tạo và để yên ở `/staff/orders`; ở cửa sổ admin đổi vai trò (hoặc khóa) tài khoản đó. Trong khoảng 30 giây cửa sổ kia tự về `/login`, không cần bấm gì. Đăng nhập lại sẽ nhận vai trò mới và vào đúng trang của vai trò đó.
- [ ] Người không phải admin vào `/admin/accounts`: bị chặn.

### F. Giao diện chung
- [ ] Nút "Tối"/"Sáng" ở header đổi chế độ; mọi trang trên đều đọc rõ.
- [ ] Thu cửa sổ còn khoảng 375px (F12, chế độ điện thoại): trang không cuộn ngang; bảng tài khoản tự cuộn trong khung.
- [ ] Bấm Tab: viền focus thấy được.

---

## 6. Test API qua Swagger (http://localhost:8080/swagger-ui.html)

Cách dùng: gọi `POST /api/auth/login`, copy `accessToken`, bấm **Authorize**, dán token (**không** gõ chữ `Bearer`). Token hết hạn sau 15 phút thì đăng nhập lại. Ổ khóa đóng chỉ có nghĩa là API cần token, không phải API bị chặn.

Lỗi trả về dạng `ProblemDetail`: có `detail`, `code`, và `errors` khi lỗi theo trường.

| Chức năng | Điều kiện cần thử | Kết quả mong đợi |
|---|---|---|
| Đăng ký | email sai định dạng, mật khẩu yếu, họ tên rỗng | 400 + `errors` theo trường |
| Đăng ký | email đã tồn tại | 4xx, `code` `ACCOUNT_EMAIL_TAKEN` |
| Đăng ký | hợp lệ | 201, tạo tài khoản role CUSTOMER, hồ sơ được tạo qua sự kiện |
| Đăng nhập | sai mật khẩu / email không có | 401 (cùng một thông báo, không lộ email có tồn tại) |
| Đăng nhập | tài khoản bị khóa | 403, `code` `AUTH_ACCOUNT_LOCKED` |
| Đăng nhập | đúng | 200, có `accessToken` + `refreshToken` |
| Refresh | refresh token hợp lệ | token mới, token cũ bị thu hồi (xoay vòng) |
| Refresh | dùng lại token cũ đã xoay | 401 và mọi refresh token của tài khoản bị thu hồi |
| Logout | refresh token | token bị thu hồi, refresh lại thất bại |
| `GET /api/auth/me` | không có token / token sai / hết hạn | 401 |
| `GET /api/auth/me` | có token | thông tin tài khoản |
| Admin API | không có token | 401 |
| Admin API | token của CUSTOMER/SALES/SHIPPER | 403 |
| Danh sách tài khoản | `q`, `role`, `status`, `page`, `size` (tối đa 100) | `{content, page:{number,size,totalElements,totalPages}}`, trang đầu là 0 |
| Tạo tài khoản | các điều kiện như đăng ký + `role` hợp lệ | 201 |
| Khóa | tự khóa chính mình | 422 `ACCOUNT_SELF_MODIFY` |
| Khóa | khóa lần hai | 422 `ACCOUNT_ALREADY_LOCKED` |
| Khóa | lý do dài hơn 500 ký tự | 400 hoặc 422 (`ACCOUNT_LOCK_REASON_INVALID`) |
| Khóa | id không tồn tại | 404 `ACCOUNT_NOT_FOUND` |
| Khóa | body `{"reason":"..."}` hoặc không body | khóa được; lý do vào nhật ký |
| Khóa | sau khi khóa | mọi refresh token bị thu hồi, đăng nhập bị từ chối, và access token cũ (còn hạn) gọi API cũng bị 401 ngay |
| Đổi vai trò | sau khi đổi | access token cũ (mang vai trò cũ) bị 401 ngay; đăng nhập lại mới nhận vai trò mới |
| Mở khóa | tài khoản đang hoạt động | 422 `ACCOUNT_NOT_LOCKED` |
| Đổi vai trò | vai trò sai (`BOSS`) | 422 `ROLE_INVALID` |
| Đổi vai trò | trùng vai trò hiện tại | 422 `ACCOUNT_ROLE_UNCHANGED` |
| Đổi vai trò | tự đổi của mình | 422 `ACCOUNT_SELF_MODIFY` |
| Hồ sơ `GET/PUT /api/profile` | PUT với SĐT sai, ngày sinh tương lai | 400/422, dữ liệu không bị đổi một nửa |
| Địa chỉ | thêm địa chỉ đầu tiên | tự là mặc định |
| Địa chỉ | thêm quá 10 | bị từ chối |
| Địa chỉ | đặt mặc định / xóa mặc định | luôn còn tối đa một mặc định; xóa mặc định thì địa chỉ khác lên thay |
| Địa chỉ | xem/sửa/xóa địa chỉ của người khác | 404 |
| Địa chỉ | id không phải UUID | 400 |
| Nhật ký | khóa, mở khóa, đổi vai trò, tạo tài khoản | có dòng trong bảng `shared.audit_logs` |

Xem nhật ký thao tác (DB ở cổng 5432; nếu dùng 5433 thì đổi `-p`):
```powershell
docker exec bookstore-db psql -U bookstore -d bookstore -c "select action, actor_id, entity_id, payload, created_at from shared.audit_logs order by created_at desc limit 10;"
```

---

## 7. Lỗi thường gặp

| Triệu chứng | Nguyên nhân | Cách xử lý |
|---|---|---|
| `mvn : The term 'mvn' is not recognized` | Máy chưa cài Maven | Dùng `.\mvnw.cmd` |
| `npm error ... package.json ENOENT` | Sai thư mục | `cd E:\KTPM\Bookstore_Online\Fe\Bookstore_Online_fe` |
| `Found another Vite dev process` | Đã có một `npm run dev` đang chạy | Dùng cửa sổ đó hoặc tắt nó; đừng dùng `--bypass-lock` |
| `Could not find a valid Docker environment` khi chạy test | Docker Desktop chưa bật, hoặc Testcontainers cũ không hợp Docker 29 | Bật Docker Desktop; dự án đã nâng Testcontainers lên 1.21.4 |
| `invalid value for parameter "TimeZone": "Asia/Saigon"` | Windows báo tên múi giờ cũ mà PostgreSQL không nhận | Đã sửa: pom ép `-Duser.timezone=UTC` và `main` đặt UTC. Cập nhật code mới nhất |
| `password authentication failed for user "bookstore"` | Cổng 5432 bị PostgreSQL cài sẵn trên máy chiếm | Dùng `DB_PORT=5433` + `DB_URL` như mục 2 |
| Swagger: API trả 401 | Token hết hạn hoặc dán thừa chữ `Bearer` | Đăng nhập lấy token mới, dán chỉ chuỗi token |
| Trang FE trắng/lỗi mạng | Backend chưa chạy | Chạy backend trước, kiểm tra http://localhost:8080/v3/api-docs |
| Muốn DB sạch | | `docker compose down -v` rồi `docker compose up -d --build` |
