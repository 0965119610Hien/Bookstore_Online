# Sinh `V9__seed_data.sql`

Dữ liệu mẫu cho mọi bảng nghiệp vụ. **Không sửa tay V9**: sửa script rồi sinh lại.

| File | Vai trò |
|---|---|
| `books.json` | 100 sách đã lọc từ Open Library (bản tiếng Việt, dữ liệu mở), **cuốn nào cũng có ảnh bìa**: tên, tác giả, ISBN, NXB, năm, số trang, ảnh bìa, thể loại. 14 tựa không bản nào ghi ISBN (sách in cũ) dùng mã edition Open Library (`OL…M`) ở cột `isbn`, không bịa ISBN |
| `pick_books.py` | Lọc dữ liệu crawl thô (`search.json` của Open Library) thành `books.json`: bỏ lỗi mã hóa và bản không có ảnh, gộp các bản cùng tựa (ISBN lấy từ bản này, ảnh từ bản kia), đảo tên tác giả Việt, gán thể loại, sửa tay vài cuốn |
| `password_hashes.txt` | bcrypt của mật khẩu mẫu (`Admin@123`, `Sales@123`, `Shipper@123`, `Customer@123`) |
| `gen_seed.py` | Sinh V9: tài khoản, hồ sơ, địa chỉ, sách, kho, 24 đơn đủ trạng thái, giao hàng, COD, đánh giá, nhật ký. Mô phỏng vòng đời đơn nên kho/COD/đánh giá khớp nhau |

```
python3 tools/seed/gen_seed.py tools/seed/books.json tools/seed/password_hashes.txt src/main/resources/db/migration/V9__seed_data.sql
mvn -q test -Dtest=SeedDataMigrationTest     # chạy đủ V0..V9 và kiểm tra số liệu chéo module
docker compose down -v && docker compose up -d --build
```

Đổi schema (thêm cột NOT NULL, đổi CHECK...) thì sửa `gen_seed.py` trong cùng PR. ID là UUID v5 cố định, nên sinh lại cho ra cùng ID.
