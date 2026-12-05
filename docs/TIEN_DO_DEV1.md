# Tiến độ Dev 1 (`shared`, `identity`, `profile`)

Cập nhật lần cuối: 2026-12-04. **Phần việc của Dev 1 đã hoàn thành; `mvn verify` xanh (131 test).**

## Tóm tắt

| Bước | Nội dung | Trạng thái |
|---|---|---|
| 0 | Schema V0/V1/V8, `Dockerfile.db`, Flyway baseline | Xong |
| 1 | Khung nền tảng (`Clock`, xử lý lỗi, phân trang, ArchUnit) | Xong |
| 2 | Hợp đồng công khai (`AccountRegistered`, 2 cổng, 2 snapshot) | Xong |
| 3 | Identity: xác thực (JWT, refresh xoay vòng, `CurrentUser`, seed) | Xong |
| 4 | Profile: hồ sơ, sổ địa chỉ, `AddressQueryPort` | Xong |
| 5 | Identity: quản trị tài khoản, `AccountQueryPort` | Xong |
| 6 | Audit log | Xong |
| 7 | Test, OpenAPI, CI | Xong |

**Việc còn lại của bạn (ngoài code):** báo Dev 2, 3, 4 (xem mục "Giao cho nhóm"); thay tên GitHub thật vào `.github/CODEOWNERS`; bật bảo vệ nhánh `main`.

## Chạy và kiểm tra

```
docker compose up -d --build       # PostgreSQL dựng từ Dockerfile.db (V0..V9, V9 là dữ liệu mẫu)
mvn spring-boot:run                # profile dev: tự tạo 4 tài khoản mẫu
mvn verify                         # cần Docker chạy (Testcontainers); CI chạy đúng lệnh này
```
- Swagger UI: `http://localhost:8080/swagger-ui.html` (nút Authorize, dán access token).
- Sửa SQL migration thì xóa volume rồi dựng lại: `docker compose down -v && docker compose up -d --build`.
- Máy chưa cài Maven: chạy qua Docker, ví dụ
  `docker run --rm -v "<thư mục Be>:/app" -v bookstore-m2:/root/.m2 -w /app maven:3.9-eclipse-temurin-21 mvn -B test`.
  Testcontainers không chạy được từ trong container Maven trên Windows; khi đó trỏ test vào một PostgreSQL **trống** bằng biến môi trường
  `TEST_DB_URL=jdbc:postgresql://<host>:5432/<db>` (kèm `TEST_DB_USER`, `TEST_DB_PASSWORD`, mặc định `bookstore`).

### Tài khoản mẫu (chỉ profile `dev`)
| Email | Mật khẩu | Role |
|---|---|---|
| admin@bookstore.vn | Admin@123 | ADMIN |
| sales@bookstore.vn | Sales@123 | SALES_STAFF |
| shipper@bookstore.vn | Shipper@123 | SHIPPER |
| customer@bookstore.vn | Customer@123 | CUSTOMER |

## Quyết định đã chốt
- `AccountRegistered(accountId, email, fullName, occurredAt)`; request đăng ký có `fullName`, profile tạo với tên này.
- `ShipperSnapshot(id, email)`: họ tên nằm ở profile, identity không biết. Cần hiện tên thì thêm sau (chỉ thêm trường).
- Đăng ký công khai luôn tạo `CUSTOMER`; nhân viên và shipper do Admin tạo. Không có xóa tài khoản, chỉ khóa.
- Mật khẩu: 8–72 ký tự, có chữ và số, băm bcrypt. Email lưu chữ thường.
- Admin không được tự khóa hoặc tự đổi role của mình (tránh hết Admin).
- Khóa tài khoản hoặc đổi role thì thu hồi mọi refresh token. **Access token đã cấp vẫn dùng được đến khi hết hạn (15 phút)**, đây là đánh đổi của JWT không kiểm tra DB mỗi request.
- Dùng lại refresh token cũ (đã xoay vòng) bị coi là lộ token: từ chối và thu hồi mọi token của tài khoản.
- Đăng nhập sai email hay sai mật khẩu đều trả cùng một thông báo; tài khoản bị khóa chỉ lộ ra khi đúng mật khẩu.
- Sổ địa chỉ tối đa 10; địa chỉ đầu tiên tự mặc định; xóa địa chỉ mặc định thì địa chỉ đầu tiên còn lại lên mặc định.
- Mã lỗi: `AUTH_*` → 401 (riêng `AUTH_ACCOUNT_LOCKED` → 403), `*_NOT_FOUND` → 404, lỗi nghiệp vụ khác → 422, tranh chấp → 409, validation → 400 kèm `errors`. Mọi lỗi có trường `code`.

## API (đều dưới `/api`)

| Method | Đường dẫn | Ai gọi | Ghi chú |
|---|---|---|---|
| POST | `/auth/register` | Guest | `{email, password, fullName}` → 201, role CUSTOMER |
| POST | `/auth/login` | Guest | `{email, password}` → `{accessToken, refreshToken, tokenType, expiresInSeconds, account}` |
| POST | `/auth/refresh` | Guest | `{refreshToken}`, xoay vòng |
| POST | `/auth/logout` | Guest | `{refreshToken}` → 204 |
| GET | `/auth/me` | Đã đăng nhập | Thông tin tài khoản |
| GET / PUT | `/profile` | Đã đăng nhập | Hồ sơ của mình (kèm địa chỉ, mặc định đứng đầu) |
| POST | `/profile/addresses` | Đã đăng nhập | 201, trả địa chỉ mới |
| PUT / DELETE | `/profile/addresses/{id}` | Đã đăng nhập | Địa chỉ người khác trả 404 |
| PUT | `/profile/addresses/{id}/default` | Đã đăng nhập | Đặt mặc định |
| GET | `/admin/accounts?role=&status=&q=&page=&size=` | ADMIN | Phân trang `{content, page{number,size,totalElements,totalPages}}` |
| GET | `/admin/accounts/{id}` | ADMIN | |
| POST | `/admin/accounts` | ADMIN | `{email, password, fullName, role}` |
| POST | `/admin/accounts/{id}/lock` và `/unlock` | ADMIN | |
| PUT | `/admin/accounts/{id}/role` | ADMIN | `{role}` |

Phân quyền chung (`SecurityConfig`): Guest chỉ gọi `POST /auth/*` (4 đường trên), `GET` dưới `/books`, `/authors`, `/publishers`, `/categories`, `/reviews`, health và tài liệu API. Mọi đường dẫn khác cần token; quyền theo role đặt bằng `@PreAuthorize` ở controller.

## Giao cho nhóm (Dev 2, 3, 4)

- **Lấy người dùng hiện tại:** `com.bookstore.shared.application.CurrentUser.get()` → `id()`, `role()`. Dùng trong controller/use case, không tin id từ client.
- **Phân quyền:** `@PreAuthorize("hasRole('SALES_STAFF') or hasRole('ADMIN')")` (tên role: `ADMIN`, `SALES_STAFF`, `CUSTOMER`, `SHIPPER`).
- **Thời gian:** inject bean `java.time.Clock`.
- **Lỗi nghiệp vụ:** ném `DomainException(code, message)`; `GlobalExceptionHandler` tự ánh xạ HTTP theo bảng trên.
- **Ghi audit:** inject `com.bookstore.shared.application.AuditLogger` (`log(actorId, action, entity, entityId, payload)`), chạy trong giao dịch của bên gọi.
- **Cổng cho ordering (Dev 3):**
  - `identity.AccountQueryPort.isActiveShipper(id)`, `listShippers()` → `ShipperSnapshot(id, email)`
  - `profile.AddressQueryPort.findAddress(accountId, addressId)` → `Optional<AddressSnapshot>` (rỗng nếu địa chỉ không thuộc tài khoản đó)
- **Public GET cho Guest:** Dev 2 đặt endpoint catalog/review dưới `/api/books`, `/api/authors`, `/api/publishers`, `/api/categories`, `/api/reviews` thì Guest xem được. Dùng đường dẫn khác thì phải báo Dev 1 thêm vào `SecurityConfig` (không ai khác sửa).
- **Chưa có endpoint "danh sách shipper cho NVBH":** Dev 3 tự mở trong `ordering` bằng `AccountQueryPort.listShippers()`.
- **Test tích hợp:** kế thừa `com.bookstore.testsupport.IntegrationTestBase` (Spring Boot + PostgreSQL thật, có sẵn `login`, `postJson`, `createAccount`...). Có sẵn `MutableClock`, `RecordingAuditLogger`, `RecordingEventPublisher` trong `testsupport`.
- Chỉ thêm, không đổi chữ ký các hợp đồng trên.

## Đã làm trong từng bước

### Bước 0. Schema và DB
- 5 bảng: `accounts`, `refresh_tokens`, `user_profiles`, `addresses`, `audit_logs` (+ `event_publication` của Spring Modulith, nằm trong V8).
- Ràng buộc: email unique, CHECK role/status, token_hash unique, FK `RESTRICT`, chỉ mục duy nhất "một địa chỉ mặc định mỗi hồ sơ".
- `Dockerfile.db` + `docker-compose.yml`; Flyway `baseline-on-migrate`, `baseline-version: 9`.

### Bước 1. Khung nền tảng
- `shared`: module OPEN; bean `Clock` UTC; `@EnableSpringDataWebSupport(VIA_DTO)`; `GlobalExceptionHandler` (kế thừa `ResponseEntityExceptionHandler` để lỗi chuẩn của MVC ra đúng 4xx).
- ArchUnit: thêm rule "web không phụ thuộc domain"; thu hẹp các rule về `com.bookstore..` vì `..web..` khớp nhầm `org.springframework.web`.

### Bước 2. Hợp đồng công khai
`AccountRegistered`, `AccountQueryPort`, `ShipperSnapshot`, `AddressQueryPort`, `AddressSnapshot`.

### Bước 3. Identity: xác thực
Domain `Account`, `RefreshToken`, `Role`, `AccountStatus`; JWT HS256 (access 15 phút, refresh 7 ngày băm SHA-256, xoay vòng, phát hiện dùng lại); `AuthFacade`; `RegisterAccountUseCase`; `SecurityConfig` (stateless, JSON 401/403); `DevAccountSeeder`.

### Bước 4. Profile
Domain `UserProfile` + `Address` (bất biến: tối đa 10, đúng một mặc định); `ProfileService`; listener `CreateProfileOnAccountRegistered` (idempotent); `AddressQueryService`.
Cài đặt lưu trữ: trước khi lưu hồ sơ đã có, bỏ cờ mặc định của mọi địa chỉ bằng một câu UPDATE, vì chỉ mục duy nhất kiểm tra ngay từng câu lệnh mà Hibernate không đảm bảo thứ tự UPDATE khi đổi hoặc xóa địa chỉ mặc định.

### Bước 5. Quản trị tài khoản
`AccountAdminService` (khóa, mở, đổi role, xem), danh sách có lọc và phân trang (`JpaAccountQueries`, Specification), `AccountQueryService`.

### Bước 6. Audit
`AuditLogger` (shared) ghi qua JDBC vào `shared.audit_logs` trong cùng giao dịch. Hành động: `ACCOUNT_REGISTERED`, `ACCOUNT_CREATED`, `ACCOUNT_LOCKED`, `ACCOUNT_UNLOCKED`, `ROLE_CHANGED`. Thao tác thất bại thì không có bản ghi.

### Bước 7. Test, OpenAPI, CI
- OpenAPI: springdoc, Swagger UI có nút Authorize.
- CI: `.github/workflows/ci.yml` chạy `mvn -B verify`.
- **131 test**, gồm: domain (Account, RefreshToken, UserProfile); application với bản giả trong bộ nhớ (AuthFacade, AccountAdminService, RegisterAccountUseCase, AccountQueryService, ProfileService); JWT (hết hạn, bị sửa, chữ ký lạ, thiếu role); 3 lớp test tích hợp trên PostgreSQL thật (API auth và admin, API profile, cổng `AccountQueryPort`, seeder dev); `ModularityTests` và `LayerRulesTest`.
- Các tình huống bắt buộc trong đề đã có test: đăng nhập sai, token hết hạn, dùng lại refresh token cũ bị từ chối, phân quyền theo role.

## Bug đã bắt và sửa nhờ test
- `UserProfile.updateInfo` gán một phần rồi mới kiểm tra: lỗi ngày sinh làm aggregate bị sửa dở. Đã đổi thành kiểm tra hết rồi mới gán.
- `GlobalExceptionHandler` bắt-tất-cả nuốt lỗi chuẩn của MVC (UUID sai định dạng trả 500). Đã kế thừa `ResponseEntityExceptionHandler`.
- Rule ArchUnit `..web..` khớp nhầm package của Spring.

## Hạn chế đã biết (chấp nhận trong phạm vi bài tập)
- Access token chưa hết hạn vẫn dùng được sau khi khóa tài khoản (tối đa 15 phút).
- Chưa có giới hạn số lần đăng nhập sai, chưa có đổi mật khẩu và đặt lại mật khẩu (ngoài phạm vi TONG_HOP).
- Chưa có test đua tranh (hai request đăng ký trùng email cùng lúc): ràng buộc unique của DB chặn và trả 409 qua `DataIntegrityViolationException`, nhưng chưa có test riêng.
- Chưa kiểm chứng `mvn verify` bằng Testcontainers trên máy này (Docker-trong-Docker không chạy được); đã chạy toàn bộ 131 test trên một PostgreSQL trống thật. Testcontainers sẽ chạy trên CI và trên máy có Maven cài sẵn.

---

## Giao diện (Dev 1) - đã làm

Repo `Bookstore_Online_fe`, theo `UI_THEME.md` (chỉ dùng token Tailwind, không hex, không màu mặc định, không gradient, không emoji). `npm run build` và `npm run lint` đều qua.

| Trang | Đường dẫn | Ghi chú |
|---|---|---|
| Đăng nhập | `/login` | Chuyển về `redirect` hoặc trang chủ theo vai trò; người đã đăng nhập bị chuyển đi |
| Đăng ký | `/register` | Họ tên, email, mật khẩu; đăng ký xong tự đăng nhập. Không có ô số điện thoại vì API đăng ký không nhận |
| Hồ sơ và sổ địa chỉ | `/account/profile` | Sửa thông tin, thêm/sửa/xóa địa chỉ (tối đa 10), đổi địa chỉ mặc định |
| Quản trị tài khoản | `/admin/accounts` | Lọc theo email/vai trò/trạng thái, phân trang, tạo tài khoản, khóa (bắt buộc nhập lý do), mở khóa, đổi vai trò; không thao tác được trên chính mình |

### Thay đổi API
- `POST /api/admin/accounts/{id}/lock` nhận thêm body tùy chọn `{ "reason": "..." }` (tối đa 500 ký tự). Lý do được ghi vào nhật ký thao tác.

### File dùng chung đã chạm (cần báo nhóm)
- `shared/api/http.ts`: 401 của `/auth/login|register|refresh|logout` không kích hoạt refresh token.
- `shared/api/types.ts`: `ProblemDetail.code`, hàm `getFieldErrors`.
- `shared/auth/*`: `auth.api.ts` (login/register/logout, `getMe` gộp `/auth/me` và `/profile`), `home-path.ts`, `account-errors.ts`.
- `shared/components/ui/`: thêm `Select`, `Textarea`, `Dialog`, `ConfirmDialog` (có `requireReason`).

### Đã kiểm tra trên trình duyệt
Chạy thật (Chromium) với backend + `npm run dev`: 46 kịch bản qua, gồm đăng nhập/đăng ký, hồ sơ, địa chỉ, quản trị tài khoản, đăng xuất, chế độ tối và màn hình 375px. Hai lỗi tìm thấy và đã sửa:
- `app/App.tsx`: F5 trên trang cần đăng nhập làm `beforeLoad` đọc `context.auth` khi còn `undefined` (bị chuyển nhầm sang `/403`). Nay chỉ `router.invalidate()` khi đã hết trạng thái `loading`.
- `app/layouts/StoreLayout.tsx`, `BackofficeLayout.tsx`: header/khung quản trị làm trang cuộn ngang ở 375px. Nay cho xuống dòng.

### Khóa/đổi vai trò có hiệu lực ngay (cập nhật sau khi test tay)
- Backend: `JwtAuthenticationFilter` đối chiếu DB mỗi request; token còn hạn nhưng tài khoản đã bị khóa hoặc đã đổi vai trò thì trả 401 (trước đây phải chờ access token hết hạn tối đa 15 phút). Có test `anAccessTokenStopsWorkingAtOnceWhenTheAccountIsLockedOrItsRoleChanges`; tổng 135 test.
- Frontend: `AuthProvider` hỏi lại `/auth/me` mỗi 30 giây và khi quay lại tab; phiên bị thu hồi thì tự về `/login`. Xóa cache người dùng khi phiên bị xóa; `safeRedirect` bỏ qua đích không thuộc khu vực của vai trò mới.
- Môi trường: `pom.xml` ép UTC + Testcontainers 1.21.4, thêm `mvnw`, `docker-compose.yml` nhận `DB_PORT` (xem `HUONG_DAN_CHAY_VA_TEST.md`).
- Bố cục: trang đăng nhập/đăng ký có cột giới thiệu; hồ sơ có đầu thẻ avatar chữ cái, thẻ địa chỉ mặc định viền primary; quản trị tài khoản gom bộ lọc, bảng, phân trang vào một thẻ, có tab lọc nhanh theo trạng thái.
