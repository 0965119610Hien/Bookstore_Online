"""Sinh V9__seed_data.sql từ books.json (crawl Open Library) + dữ liệu mẫu cho mọi bảng nghiệp vụ.

Mô phỏng vòng đời từng đơn để kho (on_hand, reserved, sổ biến động), giao hàng, COD, đánh giá khớp nhau.
Chạy: python3 -I gen_seed.py books.json hashes.txt out.sql
"""
import hashlib, json, re, sys, unicodedata, uuid
from decimal import Decimal, ROUND_HALF_UP

books_json, hashes_txt, out = sys.argv[1:4]
NS = uuid.UUID("6f1c5b0e-3d7a-4c1e-9a52-5b0f2f1d9e01")
def uid(*parts): return str(uuid.uuid5(NS, ":".join(map(str, parts))))
def q(v):
    if v is None: return "NULL"
    if isinstance(v, bool): return "true" if v else "false"
    if isinstance(v, (int, Decimal)): return str(v)
    return "'" + str(v).replace("'", "''") + "'"
def ago(days): return f"pg_temp.ago({days})"
HASH = dict(l.strip().split("=", 1) for l in open(hashes_txt) if "=" in l)
SQL = []
def emit(s=""): SQL.append(s)
def insert(table, cols, rows):
    if not rows: return
    emit(f"INSERT INTO {table} ({', '.join(cols)}) VALUES")
    emit(",\n".join("    (" + ", ".join(r) + ")" for r in rows) + ";")
    emit()

# ===================== tài khoản, hồ sơ, địa chỉ =====================
ACCOUNTS = [  # key, email, password, role, status, full name, phone
    ("admin", "admin@bookstore.vn", "Admin@123", "ADMIN", "ACTIVE", "Quản trị viên", "0905000001"),
    ("sales", "sales@bookstore.vn", "Sales@123", "SALES_STAFF", "ACTIVE", "Nhân viên bán hàng", "0905000002"),
    ("sales2", "lan.tran@bookstore.vn", "Sales@123", "SALES_STAFF", "ACTIVE", "Trần Thị Lan", "0905000003"),
    ("shipper", "shipper@bookstore.vn", "Shipper@123", "SHIPPER", "ACTIVE", "Nhân viên giao hàng", "0905000004"),
    ("shipper2", "hung.le@bookstore.vn", "Shipper@123", "SHIPPER", "ACTIVE", "Lê Văn Hùng", "0905000005"),
    ("shipper3", "tuan.pham@bookstore.vn", "Shipper@123", "SHIPPER", "LOCKED", "Phạm Minh Tuấn", "0905000006"),
    ("customer", "customer@bookstore.vn", "Customer@123", "CUSTOMER", "ACTIVE", "Khách hàng mẫu", "0912000001"),
    ("c_an", "an.nguyen@example.com", "Customer@123", "CUSTOMER", "ACTIVE", "Nguyễn Văn An", "0912000002"),
    ("c_binh", "binh.tran@example.com", "Customer@123", "CUSTOMER", "ACTIVE", "Trần Thị Bình", "0912000003"),
    ("c_chi", "chi.le@example.com", "Customer@123", "CUSTOMER", "ACTIVE", "Lê Minh Chi", "0912000004"),
    ("c_dung", "dung.pham@example.com", "Customer@123", "CUSTOMER", "ACTIVE", "Phạm Quốc Dũng", "0912000005"),
    ("c_giang", "giang.vo@example.com", "Customer@123", "CUSTOMER", "ACTIVE", "Võ Thu Giang", "0912000006"),
    ("c_khoa", "khoa.do@example.com", "Customer@123", "CUSTOMER", "LOCKED", "Đỗ Anh Khoa", "0912000007"),
]
ACC = {a[0]: uid("account", a[0]) for a in ACCOUNTS}
ADDRESSES = {  # customer -> [(receiver, phone, province, district, ward, street, default)]
    "customer": [("Khách hàng mẫu", "0912000001", "Đà Nẵng", "Hải Châu", "Thạch Thang", "54 Nguyễn Lương Bằng", True),
                 ("Khách hàng mẫu", "0912000001", "Đà Nẵng", "Sơn Trà", "An Hải Bắc", "120 Ngô Quyền", False)],
    "c_an": [("Nguyễn Văn An", "0912000002", "Hà Nội", "Cầu Giấy", "Dịch Vọng", "12 Trần Thái Tông", True)],
    "c_binh": [("Trần Thị Bình", "0912000003", "TP. Hồ Chí Minh", "Quận 3", "Võ Thị Sáu", "88 Nam Kỳ Khởi Nghĩa", True),
               ("Trần Văn Bảo", "0987000003", "TP. Hồ Chí Minh", "Bình Thạnh", "Phường 25", "15 Điện Biên Phủ", False)],
    "c_chi": [("Lê Minh Chi", "0912000004", "Huế", "Thuận Hóa", "Vĩnh Ninh", "7 Lê Lợi", True)],
    "c_dung": [("Phạm Quốc Dũng", "0912000005", "Đà Nẵng", "Liên Chiểu", "Hòa Khánh Bắc", "1 Ngô Văn Sở", True)],
    "c_giang": [("Võ Thu Giang", "0912000006", "Cần Thơ", "Ninh Kiều", "An Hòa", "30 Mậu Thân", True)],
    "c_khoa": [("Đỗ Anh Khoa", "0912000007", "Hải Phòng", "Lê Chân", "An Biên", "9 Tô Hiệu", True)],
}
acc_rows, prof_rows, addr_rows = [], [], []
for i, (key, email, pw, role, status, name, phone) in enumerate(ACCOUNTS):
    created = ago(90 - i)
    acc_rows.append([q(ACC[key]), q(email), q(HASH[pw]), q(role), q(status), created, created])
    prof_rows.append([q(uid("profile", key)), q(ACC[key]), q(name), q(phone), q(f"199{i % 10}-0{1 + i % 9}-1{i % 9}"), created, created])
    for j, a in enumerate(ADDRESSES.get(key, [])):
        addr_rows.append([q(uid("address", key, j)), q(uid("profile", key))] + [q(x) for x in a])
emit("-- ===================== identity, profile =====================")
emit("-- Mật khẩu: ADMIN Admin@123, SALES_STAFF Sales@123, SHIPPER Shipper@123, CUSTOMER Customer@123 (bcrypt).")
emit("-- shipper3 và c_khoa bị khóa (LOCKED) để thử đăng nhập bị chặn và chọn shipper không hợp lệ.")
insert("identity.accounts", ["id", "email", "password_hash", "role", "status", "created_at", "updated_at"], acc_rows)
tok = lambda s: hashlib.sha256(s.encode()).hexdigest()
insert("identity.refresh_tokens", ["id", "account_id", "token_hash", "expires_at", "revoked_at", "replaced_by", "user_agent", "created_at"], [
    [q(uid("token", 1)), q(ACC["customer"]), q(tok("seed-token-1")), ago(23), ago(29), q(uid("token", 2)), q("Mozilla/5.0 (seed)"), ago(30)],
    [q(uid("token", 2)), q(ACC["customer"]), q(tok("seed-token-2")), ago(22), "NULL", "NULL", q("Mozilla/5.0 (seed)"), ago(29)],
    [q(uid("token", 3)), q(ACC["c_khoa"]), q(tok("seed-token-3")), ago(3), ago(10), "NULL", q("Mozilla/5.0 (seed)"), ago(10)]])
insert("profile.user_profiles", ["id", "account_id", "full_name", "phone", "birthday", "created_at", "updated_at"], prof_rows)
insert("profile.addresses", ["id", "profile_id", "receiver_name", "receiver_phone", "province", "district", "ward", "street", "is_default"], addr_rows)

# ===================== catalog =====================
books = json.load(open(books_json))
assert len(books) == 100
def slugify(s):
    s = unicodedata.normalize("NFD", s.replace("đ", "d").replace("Đ", "D"))
    s = "".join(c for c in s if not unicodedata.combining(c)).lower()
    return re.sub(r"[^a-z0-9]+", "-", s).strip("-")[:120]
PARENT = "Văn học"
CHILDREN_OF_LIT = {"Văn học Việt Nam", "Văn học nước ngoài", "Trinh thám", "Giả tưởng", "Lãng mạn", "Khoa học viễn tưởng"}
cat_names = [PARENT] + sorted({c for b in books for c in b["categories"]}, key=lambda c: (c not in CHILDREN_OF_LIT, c))
CAT = {c: uid("category", c) for c in cat_names}
pub_names = sorted({b["publisher"] for b in books if b["publisher"]})
PUB = {p: uid("publisher", p) for p in pub_names}
author_names = sorted({a for b in books for a in b["authors"]})
AUT = {a: uid("author", a) for a in author_names}
PRICES = [59000, 69000, 79000, 89000, 99000, 109000, 119000, 129000, 149000, 169000, 189000]
used_slugs = set()
for i, b in enumerate(books):
    b["id"] = uid("book", b["isbn"])
    slug = slugify(b["title"]) or f"sach-{i}"
    if slug in used_slugs: slug = f"{slug}-{b['isbn'][-4:]}"
    used_slugs.add(slug); b["slug"] = slug
    if b.get("pages"):
        b["price"] = min(399000, max(49000, int(round((40000 + b["pages"] * 220) / 1000.0)) * 1000))
    else:
        b["price"] = PRICES[int(hashlib.md5(b["isbn"].encode()).hexdigest(), 16) % len(PRICES)]
    pub = f", {b['publisher']}" if b["publisher"] else ""
    year = f" ({b['year']})" if b["year"] else ""
    b["description"] = f"{b['title']} – {', '.join(b['authors'])}. Bản tiếng Việt{pub}{year}."
    b["status"] = "ACTIVE"
HIDDEN = {books[60]["id"], books[85]["id"]}          # 2 sách ngừng bán
for b in books:
    if b["id"] in HIDDEN: b["status"] = "HIDDEN"

emit("-- ===================== catalog =====================")
emit("-- 100 sách crawl từ Open Library (bản tiếng Việt, https://openlibrary.org, dữ liệu mở): tên, tác giả, ISBN, NXB,")
emit("-- năm, số trang, ảnh bìa (cuốn nào cũng có). Sách in cũ không có ISBN dùng mã edition Open Library (OL...M) ở cột isbn.")
emit("-- Giá, mô tả, thể loại do script sinh (Open Library không có giá bán VN).")
insert("catalog.authors", ["id", "name"], [[q(AUT[a]), q(a)] for a in author_names])
insert("catalog.publishers", ["id", "name"], [[q(PUB[p]), q(p)] for p in pub_names])
cat_rows = []
for c in cat_names:
    parent = CAT[PARENT] if c in CHILDREN_OF_LIT else None
    cat_rows.append([q(CAT[c]), q(parent), q(c), q(slugify(c))])
insert("catalog.categories", ["id", "parent_id", "name", "slug"], cat_rows)
# rating_avg/rating_count cập nhật ở cuối file theo review VISIBLE
book_rows = []
for i, b in enumerate(books):
    t = ago(round(120 - i * 1.1, 2))
    book_rows.append([q(b["id"]), q(b["isbn"]), q(b["title"]), q(b["slug"]), q(b["description"]), q(b["price"]), q(b["cover"]),
                      q(PUB.get(b["publisher"])), q(b["year"]), q(b.get("pages")), q(b["status"]), t, t])
insert("catalog.books", ["id", "isbn", "title", "slug", "description", "price", "cover_url", "publisher_id", "publish_year",
                         "pages", "status", "created_at", "updated_at"], book_rows)
insert("catalog.book_authors", ["book_id", "author_id"], [[q(b["id"]), q(AUT[a])] for b in books for a in dict.fromkeys(b["authors"])])
insert("catalog.book_categories", ["book_id", "category_id"], [[q(b["id"]), q(CAT[c])] for b in books for c in dict.fromkeys(b["categories"])])

# ===================== kho: nhập ban đầu =====================
NO_STOCK = {books[97]["id"], books[98]["id"], books[99]["id"]}   # chưa từng nhập: hết hàng
LOW = {books[30]["id"]: 2, books[45]["id"]: 1, books[70]["id"]: 3}
stock = {}        # book_id -> [on_hand, reserved]
moves, reservations = [], []
for i, b in enumerate(books):
    if b["id"] in NO_STOCK: continue
    qty = LOW.get(b["id"], 15 + (int(hashlib.md5(b["slug"].encode()).hexdigest(), 16) % 46))
    stock[b["id"]] = [qty, 0]
    moves.append(dict(book=b["id"], type="IMPORT", qty=qty, rtype="MANUAL", rid=None, note="Nhập kho ban đầu (dữ liệu mẫu)",
                      by=ACC["sales"], at=ago(round(119 - i * 1.1, 2))))

# ===================== đơn hàng =====================
by_title = {b["title"]: b for b in books}
active = [b for b in books if b["status"] == "ACTIVE" and b["id"] in stock and b["id"] not in LOW]
def pick(n, seed):
    out, k = [], seed
    while len(out) < n:
        b = active[(k * 37 + 11) % len(active)]
        if b not in out: out.append(b)
        k += 1
    return out
# Sách bán chạy rõ ràng: vài cuốn xuất hiện trong nhiều đơn đã giao
HOT_WANTED = ["Nhà giả kim", "Tôi thấy hoa vàng trên cỏ xanh", "Mười người da đen nhỏ", "Harry Potter và Chiếc cốc lửa",
              "Đắc nhân tâm", "Kiêu hãnh và định kiến"]
HOT = [by_title[t] for t in HOT_WANTED if t in by_title and by_title[t]["status"] == "ACTIVE" and by_title[t]["id"] in stock][:4]
assert len(HOT) == 4, HOT
ADDR_OF = {k: v[0] for k, v in ADDRESSES.items()}
def fmt(a): return f"{a[5]}, {a[4]}, {a[3]}, {a[2]}"
SCENARIOS = [  # (customer, final status, days ago placed, extra)
    ("customer", "DELIVERED", 27), ("c_an", "DELIVERED", 25), ("c_binh", "DELIVERED", 23), ("c_chi", "DELIVERED", 21),
    ("c_dung", "DELIVERED", 19), ("customer", "DELIVERED", 16), ("c_giang", "DELIVERED", 14), ("c_an", "DELIVERED", 12),
    ("c_binh", "DELIVERED", 9), ("c_chi", "DELIVERED", 7), ("customer", "DELIVERED", 5), ("c_dung", "DELIVERED", 4),
    ("c_giang", "RETURNED", 8), ("c_an", "FAILED", 6), ("c_binh", "CANCELLED_STAFF", 5), ("c_chi", "REJECTED", 3),
    ("customer", "CANCELLED_CUSTOMER", 3), ("c_dung", "SHIPPING", 2), ("c_an", "SHIPPING", 1.5), ("c_giang", "CONFIRMED", 1),
    ("c_binh", "CONFIRMED", 0.8), ("customer", "PENDING", 0.5), ("c_chi", "PENDING", 0.3), ("c_an", "PENDING", 0.1),
]
REASONS = {"RETURNED": "Khách không nhận hàng, đổi ý", "FAILED": "Không liên lạc được người nhận sau 3 lần gọi",
           "CANCELLED_STAFF": "Khách gọi điện yêu cầu hủy", "REJECTED": "Địa chỉ giao hàng không hợp lệ",
           "CANCELLED_CUSTOMER": "Đặt nhầm sách"}
NOTES = ["Giao giờ hành chính", "Gọi trước khi giao", None, None, "Gói quà giúp mình", None]
orders, items, history, deliveries, payments = [], [], [], [], []
shippers = ["shipper", "shipper2"]
# Shipper demo (shipper@bookstore.vn) nhận cả đơn khách trả (13) và đơn bị hủy sau xác nhận (15), để đăng nhập là thấy
# đủ 6 trạng thái giao hàng; shipper2 vẫn có đơn chờ lấy, đang giao, đã giao và tiền đang giữ.
SHIPPER_OF = {13: "shipper", 15: "shipper"}
for n, (cust, final, d) in enumerate(SCENARIOS, start=1):
    oid = uid("order", n)
    lines = pick(1 + n % 3, n)
    if final == "DELIVERED" and n <= 12:
        hot = HOT[n % len(HOT)]
        if hot not in lines: lines = [hot] + lines[:2]
    qtys = [1 + (n + i) % 3 for i in range(len(lines))]
    subtotal = sum(b["price"] * qn for b, qn in zip(lines, qtys))
    fee = 0 if subtotal >= 300000 else 30000
    a = ADDR_OF[cust]
    placed = d
    t_conf, t_ship, t_done = round(d - 0.08, 3), round(d - 0.6, 3), round(d - 1.5, 3)
    if t_done < 0.01: t_done = 0.01
    if t_ship <= t_done: t_ship = round(t_done + 0.05, 3)
    staff = "sales" if n % 2 else "sales2"
    shipper = SHIPPER_OF.get(n, shippers[n % 2])
    status = {"CANCELLED_STAFF": "CANCELLED", "CANCELLED_CUSTOMER": "CANCELLED"}.get(final, final)
    confirmed = final in ("CONFIRMED", "SHIPPING", "DELIVERED", "RETURNED", "FAILED", "CANCELLED_STAFF")
    shipped = final in ("SHIPPING", "DELIVERED", "RETURNED", "FAILED")
    reason = REASONS.get(final)
    handled = None if final in ("PENDING", "CANCELLED_CUSTOMER") else ACC[staff]
    if final in ("SHIPPING", "DELIVERED", "RETURNED") and not confirmed: handled = None
    # ngày đặt theo giờ VN cho mã đơn
    order_no = f"'DH' || to_char({ago(placed)} AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYMMDD') || '{n:06d}'"
    orders.append([q(oid), order_no, q(ACC[cust]), q(status), q("CASH"), q(a[0]), q(a[1]), q(fmt(a)), q(subtotal), q(fee),
                   q(subtotal + fee), q(NOTES[n % len(NOTES)]), q(reason), q(handled), q(ACC[shipper] if confirmed else None),
                   ago(placed), ago(t_conf) if confirmed else "NULL", ago(t_done) if final == "DELIVERED" else "NULL"])
    for i, (b, qn) in enumerate(zip(lines, qtys)):
        iid = uid("order_item", n, i)
        items.append(dict(id=iid, order=oid, book=b, qty=qn, cust=cust, final=final, done=t_done))
        reservations.append(dict(id=uid("reservation", n, i), order=oid, book=b["id"], qty=qn, at=ago(placed), final=final,
                                 restocked=ago(t_done) if final in ("RETURNED", "FAILED") else None))
        stock[b["id"]][1] += qn                                   # reserve
        if final in ("REJECTED", "CANCELLED_STAFF", "CANCELLED_CUSTOMER"):
            stock[b["id"]][1] -= qn                               # release
        if shipped:
            stock[b["id"]][0] -= qn; stock[b["id"]][1] -= qn      # commit
            moves.append(dict(book=b["id"], type="SALE_OUT", qty=qn, rtype="ORDER", rid=oid, note=None, by=None, at=ago(t_ship)))
        if final in ("RETURNED", "FAILED"):
            stock[b["id"]][0] += qn                               # restock
            moves.append(dict(book=b["id"], type="RETURN_IN", qty=qn, rtype="ORDER", rid=oid, note=None, by=None, at=ago(t_done)))
    h = [(None, "PENDING", ACC[cust], "CUSTOMER", None, placed)]
    if final == "CANCELLED_CUSTOMER": h.append(("PENDING", "CANCELLED", ACC[cust], "CUSTOMER", reason, t_conf))
    if final == "REJECTED": h.append(("PENDING", "REJECTED", ACC[staff], "SALES_STAFF", reason, t_conf))
    if confirmed: h.append(("PENDING", "CONFIRMED", ACC[staff], "SALES_STAFF", None, t_conf))
    if final == "CANCELLED_STAFF": h.append(("CONFIRMED", "CANCELLED", ACC[staff], "SALES_STAFF", reason, t_ship))
    if shipped: h.append(("CONFIRMED", "SHIPPING", ACC[shipper], "SHIPPER", None, t_ship))
    if final == "DELIVERED": h.append(("SHIPPING", "DELIVERED", ACC[shipper], "SHIPPER", None, t_done))
    if final == "RETURNED": h.append(("SHIPPING", "RETURNED", ACC[shipper], "SHIPPER", reason, t_done))
    if final == "FAILED": h.append(("SHIPPING", "FAILED", ACC[staff], "SALES_STAFF", reason, t_done))
    for k, (f, to, actor, role, r, t) in enumerate(h):
        history.append([q(uid("history", n, k)), q(oid), q(f), q(to), q(actor), q(role), q(r), ago(t)])
    if confirmed:
        dstatus = {"CONFIRMED": "AWAITING_PICKUP", "SHIPPING": "IN_TRANSIT", "DELIVERED": "DELIVERED", "RETURNED": "RETURNED",
                   "FAILED": "FAILED", "CANCELLED_STAFF": "CANCELLED"}[final]
        closed = {"RETURNED": t_done, "FAILED": t_done, "CANCELLED_STAFF": t_ship}.get(final)
        deliveries.append([q(uid("delivery", n)), q(oid), order_no, q(ACC[shipper]), q(dstatus), q(a[0]), q(a[1]), q(fmt(a)),
                           q(subtotal + fee), q(reason if final in ("RETURNED", "FAILED", "CANCELLED_STAFF") else None), ago(t_conf),
                           ago(t_ship) if shipped else "NULL", ago(t_done) if final == "DELIVERED" else "NULL",
                           ago(closed) if closed else "NULL"])
        pstatus, coll_by, coll_at, rem_to, rem_at, void_at = "PENDING", None, None, None, None, None
        if final == "DELIVERED":
            pstatus, coll_by, coll_at = "COLLECTED", ACC[shipper], ago(t_done)
            if n <= 9:   # đơn cũ: shipper đã nộp tiền về
                pstatus, rem_to, rem_at = "REMITTED", ACC[staff], ago(max(round(t_done - 0.5, 3), 0.005))
        elif final in ("RETURNED", "FAILED"): pstatus, void_at = "VOIDED", ago(t_done)
        elif final == "CANCELLED_STAFF": pstatus, void_at = "VOIDED", ago(t_ship)
        payments.append(dict(row=[q(uid("payment", n)), q(oid), order_no, q(subtotal + fee), q("CASH"), q(pstatus), q(coll_by),
                                  coll_at or "NULL", q(rem_to), rem_at or "NULL", void_at or "NULL", ago(t_conf)],
                             status=pstatus, staff=ACC[staff], shipper=ACC[shipper], amount=subtotal + fee, n=n, order_no=order_no,
                             rem_at=rem_at))

# điều chỉnh tay vài dòng sổ kho (MANUAL_OUT, ADJUST_IN, ADJUST_OUT)
for b, typ, qty, note in [(active[5], "MANUAL_OUT", 1, "Sách bị ẩm, loại bỏ"), (active[6], "ADJUST_IN", 2, "Kiểm kê thừa"),
                          (active[7], "ADJUST_OUT", 1, "Kiểm kê thiếu")]:
    stock[b["id"]][0] += qty if typ == "ADJUST_IN" else -qty
    moves.append(dict(book=b["id"], type=typ, qty=qty, rtype="MANUAL", rid=None, note=note, by=ACC["sales2"], at=ago(2)))
for bid, (on_hand, reserved) in stock.items():
    assert on_hand >= reserved >= 0, (bid, on_hand, reserved)

emit("-- ===================== inventory =====================")
emit("-- on_hand/reserved khớp sổ biến động và lượt giữ chỗ của các đơn bên dưới. 3 sách chưa từng nhập (hết hàng), 3 sách gần hết.")
insert("inventory.stock_items", ["book_id", "on_hand", "reserved", "updated_at"],
       [[q(bid), q(v[0]), q(v[1]), ago(0.01)] for bid, v in stock.items()])

emit("-- ===================== ordering =====================")
emit("-- 24 đơn đủ 8 trạng thái, đặt trong 27 ngày gần nhất (thời gian tính theo lúc tạo DB, để dashboard có số liệu).")
insert("ordering.orders", ["id", "order_no", "customer_id", "status", "payment_method", "receiver_name", "receiver_phone",
                           "shipping_address", "subtotal", "shipping_fee", "total", "note", "reason", "handled_by", "shipper_id",
                           "placed_at", "confirmed_at", "delivered_at"], orders)
insert("ordering.order_items", ["id", "order_id", "book_id", "title_snapshot", "unit_price", "quantity", "line_total"],
       [[q(i["id"]), q(i["order"]), q(i["book"]["id"]), q(i["book"]["title"]), q(i["book"]["price"]), q(i["qty"]),
         q(i["book"]["price"] * i["qty"])] for i in items])
insert("ordering.order_status_history", ["id", "order_id", "from_status", "to_status", "actor_id", "actor_role", "reason", "created_at"], history)
emit(f"SELECT setval('ordering.order_no_seq', {len(SCENARIOS)});")
emit()
cart_lines = [("customer", active[20], 2), ("customer", active[21], 1), ("c_dung", active[22], 1),
              ("c_dung", next(b for b in books if b["id"] in HIDDEN), 1)]   # sách đã ẩn trong giỏ: thử chặn đặt hàng
insert("ordering.carts", ["id", "user_id", "updated_at"], [[q(uid("cart", c)), q(ACC[c]), ago(0.2)] for c in ("customer", "c_dung")])
insert("ordering.cart_items", ["id", "cart_id", "book_id", "quantity"],
       [[q(uid("cart_item", c, k)), q(uid("cart", c)), q(b["id"]), q(qn)] for k, (c, b, qn) in enumerate(cart_lines)])

emit("-- giữ chỗ và sổ kho (sau orders vì có FK order_id)")
def res_status(r):
    if r["final"] in ("REJECTED", "CANCELLED_STAFF", "CANCELLED_CUSTOMER"): return "RELEASED"
    if r["final"] in ("PENDING", "CONFIRMED"): return "HELD"
    return "COMMITTED"
insert("inventory.stock_reservations", ["id", "order_id", "book_id", "quantity", "status", "created_at", "restocked_at"],
       [[q(r["id"]), q(r["order"]), q(r["book"]), q(r["qty"]), q(res_status(r)), r["at"], r["restocked"] or "NULL"] for r in reservations])
insert("inventory.stock_movements", ["id", "book_id", "type", "quantity", "reference_type", "reference_id", "note", "created_by", "created_at"],
       [[q(uid("movement", k)), q(m["book"]), q(m["type"]), q(m["qty"]), q(m["rtype"]), q(m["rid"]), q(m["note"]), q(m["by"]), m["at"]]
        for k, m in enumerate(moves)])

emit("-- ===================== delivery, payment =====================")
insert("delivery.deliveries", ["id", "order_id", "order_no", "shipper_id", "status", "receiver_name", "receiver_phone", "address",
                               "cod_amount", "reason", "assigned_at", "picked_up_at", "delivered_at", "closed_at"], deliveries)
insert("payment.cash_payments", ["id", "order_id", "order_no", "amount", "method", "status", "collected_by", "collected_at",
                                 "remitted_to", "remitted_at", "voided_at", "created_at"], [p["row"] for p in payments])

# ===================== review =====================
COMMENTS = [(5, "Sách hay, giao nhanh, đóng gói cẩn thận."), (4, "Nội dung tốt, bản dịch dễ đọc."), (5, "Đọc một mạch không dừng được!"),
            (3, "Tạm được, giấy hơi mỏng."), (4, "Đáng tiền, sẽ mua thêm sách của tác giả."), (5, None), (2, "Bìa bị móp nhẹ khi nhận."),
            (4, "Con mình rất thích."), (5, "Món quà ý nghĩa cho bạn bè."), (3, None), (4, "Cốt truyện cuốn hút.")]
reviews, rating = [], {}
delivered_items = [i for i in items if i["final"] == "DELIVERED"]
for k, it in enumerate(delivered_items[:len(COMMENTS)]):
    score, text = COMMENTS[k]
    hidden = k == 6
    t = ago(max(round(it["done"] - 0.3, 3), 0.004))
    reviews.append([q(uid("review", k)), q(it["book"]["id"]), q(ACC[it["cust"]]), q(it["id"]), q(score), q(text),
                    q("HIDDEN" if hidden else "VISIBLE"), q(ACC["sales"] if hidden else None),
                    q("Ngôn từ chưa phù hợp, chờ khách sửa" if hidden else None), t if hidden else "NULL", t, t])
    if not hidden: rating.setdefault(it["book"]["id"], []).append(score)
emit("-- ===================== review =====================")
emit("-- Đánh giá cho dòng đơn đã giao (đúng khách mua). 1 đánh giá bị ẩn bởi NVBH.")
insert("review.reviews", ["id", "book_id", "user_id", "order_item_id", "rating", "comment", "status", "hidden_by", "hidden_reason",
                          "hidden_at", "created_at", "updated_at"], reviews)
emit("-- Điểm sách chỉ tính đánh giá VISIBLE (giống BookRatingPort), làm tròn 1 chữ số")
for bid, scores in rating.items():
    avg = (Decimal(sum(scores)) / len(scores)).quantize(Decimal("0.1"), ROUND_HALF_UP)
    emit(f"UPDATE catalog.books SET rating_avg = {avg}, rating_count = {len(scores)} WHERE id = {q(bid)};")
emit()

# ===================== shared =====================
audit = [[q(uid("audit", "lock", k)), q(ACC["admin"]), q("ACCOUNT_LOCKED"), q("Account"), q(ACC[key]),
          q(json.dumps({"email": email, "reason": why}, ensure_ascii=False)) + "::jsonb", ago(days)]
         for k, (key, email, why, days) in enumerate([("shipper3", "tuan.pham@bookstore.vn", "Nghỉ việc", 15),
                                                       ("c_khoa", "khoa.do@example.com", "Nhiều lần bom hàng", 10)])]
for key, email, role in [("sales2", "lan.tran@bookstore.vn", "SALES_STAFF"), ("shipper2", "hung.le@bookstore.vn", "SHIPPER")]:
    audit.append([q(uid("audit", "create", key)), q(ACC["admin"]), q("ACCOUNT_CREATED"), q("Account"), q(ACC[key]),
                  q(json.dumps({"email": email, "role": role})) + "::jsonb", ago(80)])
hidden_review = next(r for r in reviews if r[6] == "'HIDDEN'")
audit.append([q(uid("audit", "review")), q(ACC["sales"]), q("REVIEW_HIDDEN"), q("Review"), hidden_review[0],
              q(json.dumps({"reason": "Ngôn từ chưa phù hợp, chờ khách sửa"}, ensure_ascii=False)) + "::jsonb", ago(3)])
for p in payments:
    if p["status"] == "REMITTED":
        audit.append([q(uid("audit", "remit", p["n"])), q(p["staff"]), q("CASH_REMITTED"), q("CashPayment"), q(uid("payment", p["n"])),
                      f"jsonb_build_object('orderNo', {p['order_no']}, 'amount', {p['amount']}, 'collectedBy', {q(p['shipper'])})", p["rem_at"]])
emit("-- ===================== shared =====================")
emit("-- Nhật ký thao tác khớp dữ liệu trên. Không seed public.event_publication: đó là hàng đợi sự kiện của Spring Modulith,")
emit("-- bản ghi chưa hoàn tất sẽ bị phát lại khi khởi động.")
insert("shared.audit_logs", ["id", "actor_id", "action", "entity", "entity_id", "payload", "created_at"], audit)

header = """-- V9: dữ liệu mẫu (seed) cho môi trường dev/demo. Sinh bằng tools/seed/gen_seed.py từ dữ liệu crawl, không sửa tay.
-- Chạy sau V0..V8 (schema). Thời gian tính lùi từ lúc tạo DB (pg_temp.ago), nên "30 ngày gần nhất" luôn có số liệu.
-- Test tích hợp không chạy file này (spring.flyway.target=8 trong src/test/resources/application.properties).

-- Hàm tạm trong phiên: thời điểm cách đây {days} ngày (cho phép số lẻ).
CREATE FUNCTION pg_temp.ago(days numeric) RETURNS timestamptz LANGUAGE sql AS $$ SELECT now() - make_interval(secs => days * 86400) $$;
"""
open(out, "w").write(header + "\n" + "\n".join(SQL).rstrip() + "\n")
print("books", len(books), "orders", len(orders), "items", len(items), "movements", len(moves), "reviews", len(reviews), "audit", len(audit))
