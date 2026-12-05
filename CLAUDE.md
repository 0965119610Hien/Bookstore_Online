# Bookstore Online: Backend

Java 21, Spring Boot 3.4, PostgreSQL 16, Flyway, Spring Modulith, ArchUnit, JWT (jjwt). Không dùng Lombok, không dùng MapStruct.
**Modular Monolith + DDD**, mỗi module theo Hexagonal. Thanh toán chỉ tiền mặt (COD).
Frontend: repo `Bookstore_Online_fe`, gọi API qua `/api` (Vite proxy sang `http://localhost:8080`, không cắt tiền tố), nên mọi controller đặt dưới `/api/...`.

## Lệnh
```
docker compose up -d --build   # PostgreSQL 16 dựng từ Dockerfile.db (db/user/password: bookstore)
mvn spring-boot:run      # profile mặc định: dev
mvn test                 # gồm ModularityTests (Spring Modulith) và LayerRulesTest (ArchUnit)
mvn verify               # CI chạy lệnh này, phải xanh trước khi mở PR
```

## Tài liệu thiết kế (đọc trước khi code nghiệp vụ)
- `docs/TONG_HOP.md`: quyết định đã chốt, phân quyền, cổng công khai, vòng đời đơn, sự kiện miền, pattern, phân công.
- `docs/bookstore.dbml`: lược đồ CSDL, nguồn để viết migration. Tên trường DTO = tên cột chuyển sang camelCase.
- `docs/BookStore_DDD.html`: sơ đồ tương tác giữa các module.

## Cấu trúc module
```
com/bookstore/
├─ BookstoreApplication.java
├─ shared/                  Shared kernel, module OPEN (xem package-info.java)
│  ├─ domain/               AggregateRoot, DomainEvent, DomainException
│  ├─ application/  infrastructure/
├─ identity/ profile/ catalog/ inventory/ review/ ordering/ delivery/ payment/ dashboard/
│  ├─ *Port.java, *Event.java, *Snapshot.java    HỢP ĐỒNG CÔNG KHAI, ở gốc package
│  ├─ domain/               aggregate, entity, value object, interface repository (Java thuần)
│  ├─ application/          use case (@Transactional), facade, listener sự kiện, query/ (đọc)
│  ├─ infrastructure/
│  │  └─ persistence/       entity JPA, Spring Data repository, mapper, adapter
│  └─ web/                  controller + dto/ (request/response)
```

## Quy tắc phụ thuộc

| Tầng | Được import | Không được import |
|---|---|---|
| `domain` | JDK, `shared.domain`, sự kiện ở gốc package của chính module | Spring, JPA, Jackson, tầng khác |
| `application` | `domain` của mình, hợp đồng ở gốc package module khác, Spring (`@Service`, `@Transactional`, `ApplicationEventPublisher`) | `infrastructure`, `web` |
| `infrastructure` | `domain`, `application` | `web` |
| `web` | `application` (use case, command, view) | `domain` (dùng String/UUID/long thay cho kiểu domain) |

- Module khác chỉ được dùng **gốc package** của module (cổng, sự kiện, snapshot). Package con là nội bộ, Spring Modulith sẽ báo lỗi nếu import. Riêng `shared` là module OPEN, ai cũng dùng được package con của nó.
- **Mọi phụ thuộc chỉ đi một chiều**: `catalog, identity, profile → inventory → ordering → review, delivery, payment → dashboard`. "Phụ thuộc" gồm cả **gọi cổng** và **nghe sự kiện**: listener import record sự kiện nên phụ thuộc module phát, và Spring Modulith báo vòng nếu hai module nghe sự kiện của nhau. Module sau muốn báo ngược cho module trước thì **gọi cổng của module trước** (vd delivery gọi `ordering.OrderFulfillmentPort`), không phát sự kiện cho nó nghe. Chi tiết: `docs/TONG_HOP.md` mục 3.
- Chéo module chỉ giữ `UUID`: không `@ManyToOne` sang entity module khác, không JOIN bảng module khác.
- Sự kiện và snapshot là record chỉ chứa `UUID`, `String`, `long`, `int`, `Instant`, enum công khai hoặc record snapshot khác. Không đưa aggregate/entity vào.
- `shared/` chỉ chứa thứ không có nghiệp vụ của module nào. Sửa `shared` phải qua chủ module (Dev 1).

## Lưu trữ: domain model tách khỏi entity JPA

Domain không được dùng `jakarta.persistence` (ArchUnit chặn), nên mỗi aggregate có **2 lớp**: domain model trong `domain/` và entity JPA trong `infrastructure/persistence/`, nối với nhau bằng mapper viết tay. Ví dụ đầy đủ với `ordering` ở dưới; module khác làm theo cùng khuôn.

```
ordering/
├─ OrderConfirmed.java                        sự kiện công khai (record implements DomainEvent)
├─ domain/order/
│  ├─ Order.java  OrderLine.java  OrderId.java  OrderStatus.java
│  └─ OrderRepository.java                    interface, do domain định nghĩa
├─ application/
│  ├─ ConfirmOrderUseCase.java  ConfirmOrderCommand.java
│  └─ query/OrderQueries.java  OrderSummaryView.java
└─ infrastructure/persistence/                 mọi class đều package-private
   ├─ OrderJpaEntity.java  OrderItemJpaEntity.java
   ├─ OrderJpaRepository.java                  Spring Data
   ├─ OrderMapper.java                         domain ⇄ entity
   ├─ JpaOrderRepository.java                  implements OrderRepository
   └─ JpaOrderQueries.java                     implements OrderQueries
```

### 1. Domain model: Java thuần, có hành vi, không setter
- **Hai lối vào:** `place(...)` (hoặc `create(...)`) để tạo mới, có kiểm tra bất biến và phát sự kiện; `restore(...)` chỉ mapper gọi để dựng lại từ DB, không kiểm tra, không phát sự kiện.
- Trạng thái chỉ đổi qua hành vi (`confirm`, `cancel`, `markShipping`...). Vi phạm quy tắc thì ném `DomainException(code, message)`, code dạng `UPPER_SNAKE` (vd `ORDER_INVALID_TRANSITION`).
- ID là UUID do domain/repository sinh (`OrderId(UUID)`), **không** dùng `@GeneratedValue`.
- Thời gian truyền vào dưới dạng `Instant now` từ use case, domain không tự gọi `Instant.now()` (để test được).
- Domain giữ trường `Integer version` chỉ để mapper chép qua lại; `null` nghĩa là aggregate mới chưa lưu.

```java
package com.bookstore.ordering.domain.order;

public class Order extends AggregateRoot {
    private final OrderId id;
    private final UUID customerId;
    private final List<OrderLine> lines;
    private final long total;              // VND
    private OrderStatus status;
    private UUID handledBy;
    private String reason;
    private final Instant placedAt;
    private Instant confirmedAt;
    private final Integer version;

    private Order(OrderId id, UUID customerId, List<OrderLine> lines, long total, OrderStatus status,
                  UUID handledBy, String reason, Instant placedAt, Instant confirmedAt, Integer version) {
        this.id = id; this.customerId = customerId; this.lines = List.copyOf(lines); this.total = total;
        this.status = status; this.handledBy = handledBy; this.reason = reason;
        this.placedAt = placedAt; this.confirmedAt = confirmedAt; this.version = version;
    }

    /** Tạo mới: kiểm tra bất biến. */
    public static Order place(OrderId id, UUID customerId, List<OrderLine> lines, Instant now) {
        if (lines.isEmpty()) throw new DomainException("ORDER_EMPTY", "Đơn hàng phải có ít nhất một sách");
        long total = lines.stream().mapToLong(OrderLine::lineTotal).sum();
        return new Order(id, customerId, lines, total, OrderStatus.PENDING, null, null, now, null, null);
    }

    /** Chỉ dùng trong mapper. */
    public static Order restore(OrderId id, UUID customerId, List<OrderLine> lines, long total, OrderStatus status,
                                UUID handledBy, String reason, Instant placedAt, Instant confirmedAt, Integer version) {
        return new Order(id, customerId, lines, total, status, handledBy, reason, placedAt, confirmedAt, version);
    }

    public void confirm(UUID staffId, UUID shipperId, Instant now) {
        status = status.transitionTo(OrderStatus.CONFIRMED);   // ném DomainException nếu không hợp lệ
        handledBy = staffId;
        confirmedAt = now;
        register(new OrderConfirmed(id.value(), shipperId, total, now));
    }

    public OrderId id() { return id; }
    public OrderStatus status() { return status; }
    public Integer version() { return version; }
    // ... getter khác, không có setter
}
```

```java
public interface OrderRepository {
    OrderId nextId();
    Optional<Order> findById(OrderId id);
    void save(Order order);
}
```

### 2. Entity JPA: chỉ là ánh xạ bảng
- Đặt trong `infrastructure/persistence`, **package-private** (cả entity, Spring Data repository, mapper, adapter) để không ai ngoài package dùng được.
- `@Table(schema = "<module>", name = "...")` theo đúng `bookstore.dbml`.
- `@Version Integer version` (cột `version int`). Version `null` thì Spring Data coi là bản ghi mới (INSERT), có giá trị thì merge (UPDATE + optimistic lock).
- Trong cùng aggregate dùng `@OneToMany(mappedBy = ..., cascade = ALL, orphanRemoval = true)`. Chéo aggregate/module chỉ để cột `UUID`.
- Enum của domain dùng thẳng trong entity với `@Enumerated(EnumType.STRING)` (infrastructure được import domain).
- Kiểu Java phải khớp kiểu cột, vì `ddl-auto: validate` sẽ báo lỗi khi khởi động: `uuid ↔ UUID`, `bigint ↔ long/Long`, `int ↔ int/Integer`, `varchar ↔ String`, `timestamptz ↔ Instant`, `boolean ↔ boolean`.

```java
package com.bookstore.ordering.infrastructure.persistence;

@Entity
@Table(schema = "ordering", name = "orders")
class OrderJpaEntity {
    @Id UUID id;
    @Column(name = "customer_id", nullable = false) UUID customerId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) OrderStatus status;
    @Column(nullable = false) long total;
    @Column(name = "handled_by") UUID handledBy;
    String reason;
    @Column(name = "placed_at", nullable = false) Instant placedAt;
    @Column(name = "confirmed_at") Instant confirmedAt;
    @Version Integer version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    List<OrderItemJpaEntity> items = new ArrayList<>();

    protected OrderJpaEntity() {}
}

interface OrderJpaRepository extends JpaRepository<OrderJpaEntity, UUID> {}
```

### 3. Mapper: viết tay, 2 chiều
```java
final class OrderMapper {
    private OrderMapper() {}

    static Order toDomain(OrderJpaEntity e) {
        var lines = e.items.stream().map(OrderMapper::toDomain).toList();
        return Order.restore(new OrderId(e.id), e.customerId, lines, e.total, e.status,
                e.handledBy, e.reason, e.placedAt, e.confirmedAt, e.version);
    }

    static OrderJpaEntity toEntity(Order o) {
        var e = new OrderJpaEntity();
        e.id = o.id().value();
        e.status = o.status();
        e.version = o.version();       // giữ version để optimistic lock hoạt động
        // ... chép các trường còn lại; dòng con nhớ gán ngược item.order = e
        return e;
    }
}
```

### 4. Adapter repository
```java
@Repository
class JpaOrderRepository implements OrderRepository {
    private final OrderJpaRepository jpa;

    JpaOrderRepository(OrderJpaRepository jpa) { this.jpa = jpa; }

    @Override public OrderId nextId() { return new OrderId(UUID.randomUUID()); }

    @Override public Optional<Order> findById(OrderId id) {
        return jpa.findById(id.value()).map(OrderMapper::toDomain);
    }

    @Override public void save(Order order) {
        jpa.save(OrderMapper.toEntity(order));   // version null → persist, ngược lại → merge
    }
}
```
- `save` trả `void`: sau khi lưu, đối tượng domain có version cũ, không dùng tiếp để lưu lần nữa. Cần thì `findById` lại.
- Hai người cùng sửa một bản ghi: bản lưu sau bị `ObjectOptimisticLockingFailureException`, GlobalExceptionHandler trả 409.

### 5. Use case (application): load, gọi hành vi, lưu, phát sự kiện
```java
@Service
public class ConfirmOrderUseCase {
    private final OrderRepository orders;
    private final AccountQueryPort accounts;          // cổng công khai của identity
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ConfirmOrderUseCase(OrderRepository orders, AccountQueryPort accounts,
                               ApplicationEventPublisher events, Clock clock) {
        this.orders = orders; this.accounts = accounts; this.events = events; this.clock = clock;
    }

    @Transactional
    public void handle(ConfirmOrderCommand cmd) {
        if (!accounts.isActiveShipper(cmd.shipperId()))
            throw new DomainException("SHIPPER_INVALID", "Shipper không tồn tại hoặc đã bị khóa");
        var order = orders.findById(new OrderId(cmd.orderId()))
                .orElseThrow(() -> new DomainException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng"));
        order.confirm(cmd.staffId(), cmd.shipperId(), clock.instant());
        orders.save(order);
        order.pullEvents().forEach(events::publishEvent);   // luôn sau save, trong cùng giao dịch
    }
}
```
- Command là record trong `application/` chỉ chứa kiểu đơn giản (UUID, String, long), web tạo command từ request DTO.
- Bên nghe sự kiện ở module khác dùng `@ApplicationModuleListener` (chạy sau commit, giao dịch riêng). Listener nằm ở `application/` của module nghe, và chỉ nghe sự kiện của module **đứng trước** nó (xem quy tắc phụ thuộc).
- Thao tác phải khớp tuyệt đối với thay đổi của aggregate (vd tồn kho khi đổi trạng thái đơn) thì gọi cổng trong **cùng giao dịch**, không dùng sự kiện.

### 6. Đọc dữ liệu cho màn hình (CQRS nhẹ)
Ghi luôn đi qua aggregate. **Đọc danh sách, phân trang, chi tiết để hiển thị** thì không dựng aggregate: khai báo interface trong `application/query/`, cài đặt trong `infrastructure/persistence/` bằng JPQL constructor expression hoặc projection.
```java
// application/query
public record OrderSummaryView(UUID id, String orderNo, String status, long total, Instant placedAt) {}

public interface OrderQueries {
    Page<OrderSummaryView> findForStaff(String status, Pageable pageable);
    Page<OrderSummaryView> findForCustomer(UUID customerId, Pageable pageable);
}
```
- View dùng `String` cho trạng thái để `web` không phải import enum domain.
- Controller trả `new PagedModel<>(page)`. FE đọc theo `PageResponse<T>` (`{ content, page: { number, size, totalElements, totalPages } }`, trang bắt đầu từ 0).

## Web
- Controller trong `web/`, đường dẫn `/api/...` (vd `/api/orders`, `/api/staff/orders/{id}/confirm`). Request/response DTO là record trong `web/dto/`, có Bean Validation (`@NotNull`, `@Size`...).
- **Người dùng hiện tại** (Dev 1 đã cài JWT, xem `identity.infrastructure.security`):
  - Lấy bằng `com.bookstore.shared.application.CurrentUser.get()` → `id()` (accountId), `role()` (`ADMIN`, `SALES_STAFF`, `CUSTOMER`, `SHIPPER`). Principal trong SecurityContext chính là `CurrentUser`; đừng dùng `Authentication.getName()`.
  - Quyền Spring là `ROLE_<role>`, mỗi tài khoản một role.
  - Test controller (`@WebMvcTest`): đặt principal là `CurrentUser`, vd `.with(authentication(new UsernamePasswordAuthenticationToken(new CurrentUser(id, "CUSTOMER"), null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))))`. `@WithMockUser` không đủ vì principal không phải `CurrentUser`. Test tích hợp kế thừa `testsupport.IntegrationTestBase` (`accessTokenFor(role)`, `postJson`...).
- Phân quyền bằng `@PreAuthorize("hasRole('SALES_STAFF') or hasRole('ADMIN')")` (`@EnableMethodSecurity` bật trong `SecurityConfig`). Kiểm tra sở hữu (khách chỉ xem đơn của mình, shipper chỉ chuyến được giao) làm trong use case/query bằng id người dùng hiện tại, không tin id gửi từ client.
- Guest chỉ gọi được `POST /api/auth/*` và `GET` dưới `/api/books`, `/api/authors`, `/api/publishers`, `/api/categories`, `/api/reviews`. Cần đường dẫn công khai khác thì báo Dev 1 thêm vào `SecurityConfig`.
- Lỗi trả `ProblemDetail` (RFC 9457) qua `shared.infrastructure.error.GlobalExceptionHandler`, mọi lỗi có `code`: `AUTH_*` → 401 (`AUTH_ACCOUNT_LOCKED` → 403), `*_NOT_FOUND` → 404, `DomainException` khác → 422, optimistic lock → 409 `CONCURRENT_MODIFICATION`, validation → 400 kèm `errors`. FE hiện `detail`. Module chỉ viết handler riêng (`@RestControllerAdvice(basePackages = ...)`) cho lỗi cần thêm trường.
- Tiền là số nguyên VND (`long`), thời gian là `Instant` (ISO-8601 UTC), JSON camelCase.

## CSDL và migration
- Mỗi module một schema PostgreSQL, FK thật kể cả chéo module, `ON DELETE RESTRICT`. Không xóa cứng sách/tài khoản, đổi `status`.
- Migration cố định **10 file**: `V0`..`V8` là schema của từng module (theo hướng FK), `V9__seed_data.sql` là dữ liệu mẫu. Không thêm file mới. Dự án chưa deploy nên đổi schema thì **sửa thẳng file của module mình** (chỉ chủ module sửa), rồi dựng lại DB dev: `docker compose down -v && docker compose up -d --build`. FK chéo module chỉ trỏ tới module có số phiên bản nhỏ hơn.
- Cột enum: dùng `varchar(20)` + `CHECK (col IN (...))` thay cho kiểu enum native của PostgreSQL, để khớp `@Enumerated(EnumType.STRING)` mà không cần cấu hình thêm. (Nếu đã dùng enum native thì entity phải thêm `@JdbcTypeCode(SqlTypes.NAMED_ENUM)`.)
- Bảng có `version int not null default 0` cho mọi aggregate root.
- Hibernate để `ddl-auto: validate`: chỉ kiểm tra bảng/cột có và kiểu tương thích, **không** tự tạo/sửa schema. Thêm/đổi field entity thì sửa file V của module tương ứng (CHECK, FK, index viết tay), rồi dựng lại DB.

## Kiểm thử
- Domain: unit test thuần JUnit, không Spring, không DB (vd bảng chuyển trạng thái hợp lệ/không hợp lệ của `OrderStatus`).
- Adapter/query: `@DataJpaTest` + Testcontainers PostgreSQL, để Flyway chạy migration thật.
- Unit test application/web được dùng bản giả trong bộ nhớ hoặc Mockito cho cổng (chạy nhanh, không DB).
- Test tích hợp chỉ migrate tới V8 (`spring.flyway.target=8` trong `src/test/resources/application.properties`), không có dữ liệu mẫu; `SeedDataMigrationTest` kiểm tra riêng V9.
- Test tích hợp (`testsupport.IntegrationTestBase`) dùng **module thật**, không có cổng giả trong `src/main`: cần sách thì `createBookInStock(title, price, stock)` (tạo qua API NVBH, có tồn), `hideBook(id)`. Mỗi test tạo dữ liệu riêng, không dựa vào dữ liệu mẫu.
- Không tắt hay nới `ModularityTests`/`LayerRulesTest` để cho qua; sửa code cho đúng ranh giới.

## Phân công và quy trình
| Người | Module | Migration |
|---|---|---|
| Dev 1 | `shared`, `identity`, `profile` (+ khung dự án, CI) | V0, V1, V8 |
| Dev 2 | `catalog`, `inventory`, `review` | V2, V4, V7 |
| Dev 3 | `ordering` | V3 |
| Dev 4 | `delivery`, `payment`, `dashboard` | V5, V6 |
| Chung | dữ liệu mẫu | V9 |

- Chỉ sửa package module của mình; sửa module khác qua PR để chủ module duyệt (`.github/CODEOWNERS`).
- Đổi chữ ký cổng hoặc sự kiện công khai phải báo cả nhóm. Chỉ thêm, không đổi/xóa sau khi chốt.
- Nhánh `feature/<module>-<mô-tả>`, PR nhỏ, `mvn verify` phải xanh.

### Commit message (Conventional Commits)
Dòng đầu `<type>(<scope>): <mô tả>`: tiếng Việt không dấu, viết thường, không chấm cuối, tối đa 72 ký tự.

| type | Khi nào |
|---|---|
| `feat` | Thêm chức năng, API, trang, migration mới |
| `fix` | Sửa lỗi |
| `refactor` | Đổi cấu trúc code, không đổi hành vi (kể cả merge `main` có sửa code cho khớp) |
| `test` | Thêm/sửa test |
| `docs` | Chỉ sửa tài liệu (`*.md`, dbml, `CLAUDE.md`) |
| `chore` | Việc lặt vặt không đụng code chạy: merge thuần `chore(merge): ...`, dọn file, cấu hình |
| `build`, `ci`, `perf`, `style` | Build/dependency, CI, hiệu năng, định dạng code |

- `scope` là tên module (`ordering`, `identity`, `catalog`, `shared`, `contracts`...); đụng nhiều module thì liệt kê `feat(shared,identity): ...` hoặc bỏ scope.
- Thân (không bắt buộc): cách dòng đầu một dòng trống, gạch đầu dòng nói đã đổi gì và vì sao.
- Đổi/xóa chữ ký cổng, sự kiện công khai hoặc API đã có (phá tương thích): thêm `!`, vd `feat(identity)!: ...`, và dòng `BREAKING CHANGE: ...` trong thân.
- Ví dụ: `feat(ordering): them API huy don cho khach`, `fix(profile): sua loi dat dia chi mac dinh`, `docs: cap nhat quy uoc migration`.
- Chỉ sửa lịch sử (amend, rebase, force push) trên nhánh feature của mình, push bằng `--force-with-lease`. Không bao giờ force push `main`.

## Nền tảng có sẵn (Dev 1, xem `docs/TIEN_DO_DEV1.md`)
- `CurrentUser`, JWT + `SecurityConfig` (`@EnableMethodSecurity`), bean `Clock` (UTC), `AuditLogger`, `GlobalExceptionHandler`, `@EnableSpringDataWebSupport(VIA_DTO)`.
- Bảng `event_publication` nằm trong `V8__shared_audit.sql`.
- `LayerRulesTest` có rule "web không phụ thuộc domain"; `archRule.failOnEmptyShould=false`.
- Test tích hợp: `testsupport.IntegrationTestBase` (Testcontainers 1.21, hoặc `TEST_DB_URL`), profile `test`.
- Chạy DB: `docker compose up -d --build` (dựng từ `Dockerfile.db`); Flyway `baseline-version: 9`. Tài khoản mẫu profile `dev`: xem `docs/TIEN_DO_DEV1.md`. Dữ liệu mẫu cho mọi bảng (100 sách, kho, 24 đơn đủ trạng thái, giao hàng, COD, đánh giá): `V9__seed_data.sql`, chạy khi dựng DB.
