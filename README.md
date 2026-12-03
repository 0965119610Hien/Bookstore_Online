# Bookstore online

Web bán sách online. Java 21, Spring Boot 3, PostgreSQL. Modular Monolith + DDD, mỗi module theo Hexagonal.
Thanh toán chỉ bằng tiền mặt (COD). Tổng hợp thiết kế và phân công: **`docs/TONG_HOP.md`**. Sơ đồ tương tác: `docs/BookStore_DDD.html`. Sơ đồ CSDL: `docs/bookstore.dbml` (dán vào dbdiagram.io).
Quy ước code (tầng, lưu trữ domain/JPA, use case, migration): **`CLAUDE.md`**. Module ordering (API, quy tắc, cổng): `docs/ORDERING.md`.

## Chạy
```
docker compose up -d        # PostgreSQL 16 (db/user/password: bookstore)
mvn spring-boot:run
mvn test                    # gồm kiểm tra ranh giới module (Spring Modulith) và tầng (ArchUnit)
```

## Chia việc

| Phần | Người | Module | Migration |
|---|---|---|---|
| 1 | Dev 1 | shared, identity, profile (+ khung dự án, CI) | V1, V2, V9 |
| 2 | Dev 2 | catalog, inventory, review | V3, V5, V8 |
| 3 | Dev 3 | ordering | V4 |
| 4 | Dev 4 | delivery, payment, dashboard | V6, V7 |

## Quy ước
- Package: `com.bookstore.<module>.{domain|application|infrastructure|web}`. Gốc package module chứa hợp đồng công khai (cổng, sự kiện, DTO snapshot); package con là nội bộ.
- Module chỉ gọi nhau qua cổng ở gốc package hoặc qua sự kiện miền. Entity JPA chỉ giữ `UUID` của module khác.
- Phụ thuộc đồng bộ chỉ đi một chiều: catalog, identity, profile → inventory → ordering → review. Chiều ngược lại đi bằng sự kiện.
- Migration V1-V9 đã đặt sẵn tên. Sau lần merge đầu, thay đổi schema bằng file mới `V<yyyyMMddHHmm>__mo_ta.sql`.
- Mỗi người chỉ sửa module của mình; sửa module khác qua PR để chủ module duyệt (`.github/CODEOWNERS`).
