import json, glob, re, sys, unicodedata
src, out = sys.argv[1], sys.argv[2]
VN = set("ăâđêôơưàáạảãằắặẳẵầấậẩẫèéẹẻẽềếệểễìíịỉĩòóọỏõồốộổỗờớợởỡùúụủũừứựửữỳýỵỷỹ")
ALLOWED = re.compile(r"^[0-9A-Za-zÀ-ỹĐđ\s\.,:;!?'\"()\-–&/+#]+$")
def clean(s):
    if not s: return None
    s = unicodedata.normalize("NFC", s).strip().strip("=/:;, ").strip()
    if any(unicodedata.combining(c) for c in s): return None      # còn dấu rời: lỗi mã hóa
    if not ALLOWED.match(s): return None
    return re.sub(r"\s+", " ", s)
def is_vn(s): return any(c in VN for c in s.lower())
SYL = re.compile(r"^(ngh|ng|nh|ch|gh|gi|kh|ph|qu|th|tr|b|c|d|đ|g|h|k|l|m|n|p|r|s|t|v|x)?(uyê|uyu|uya|oai|oay|uây|uôi|ươi|ươu|iêu|yêu|oeo|ai|ao|au|ay|âu|ây|eo|êu|ia|iê|yê|iu|oa|oă|oe|oi|ôi|ơi|ua|uâ|uê|ui|uô|uơ|uy|ưa|ưi|ươ|ưu|a|ă|â|e|ê|i|o|ô|ơ|u|ư|y)(ch|ng|nh|c|m|n|p|t)?$")
def base(w):
    out=[]
    for ch in unicodedata.normalize("NFD", w):
        if unicodedata.combining(ch) and ch not in "\u0306\u0302\u031b": continue
        out.append(ch)
    return unicodedata.normalize("NFC","".join(out))
def plausible(title):
    for w in re.findall(r"[A-Za-zÀ-ỹĐđ]+", title):
        if any(a.islower() and b.isupper() for a, b in zip(w, w[1:])): return False
        if any(c in VN for c in w.lower()) and not SYL.match(base(w.lower())): return False
    return True
PUB = [("kim đồng","NXB Kim Đồng"),("hội nhà văn","NXB Hội Nhà Văn"),("hoi nha van","NXB Hội Nhà Văn"),("nhà văn","NXB Hội Nhà Văn"),
       ("trẻ","NXB Trẻ"),("tre","NXB Trẻ"),("văn học","NXB Văn học"),("van hoc","NXB Văn học"),("vh","NXB Văn học"),("lao đ","NXB Lao Động"),("lao dong","NXB Lao Động"),
       ("thế giới","NXB Thế Giới"),("the gioi","NXB Thế Giới"),("gioi","NXB Thế Giới"),("thời đại","NXB Thời Đại"),("thoi dai","NXB Thời Đại"),("phụ nữ","NXB Phụ Nữ"),
       ("thanh niên","NXB Thanh Niên"),("dân trí","NXB Dân Trí"),("hồng đức","NXB Hồng Đức"),("tổng hợp","NXB Tổng hợp TP.HCM"),("vhsg","NXB Văn hóa Sài Gòn"),
       ("văn hóa","NXB Văn hóa - Văn nghệ"),("tri thức","NXB Tri Thức"),("giáo dục","NXB Giáo Dục"),("chính trị","NXB Chính trị Quốc gia"),("đà nẵng","NXB Đà Nẵng")]
def publisher(names):
    for n in names or []:
        l = unicodedata.normalize("NFC", n).lower()
        for k, v in PUB:
            if re.search(r"(^|[^a-zà-ỹ])" + re.escape(k) + r"($|[^a-zà-ỹ])", l): return v
    return None
CATS = [("Thiếu nhi", ["juvenile","children"]), ("Giả tưởng", ["fantasy","magic","wizards"]), ("Trinh thám", ["detective","mystery","murder","crime"]),
        ("Khoa học viễn tưởng", ["science fiction","dystopia"]), ("Lãng mạn", ["romance","love stories"]), ("Tiểu sử - Hồi ký", ["biography","memoir","autobiography"]),
        ("Lịch sử", ["history"]), ("Kỹ năng sống", ["self-help","success","psychology","conduct of life","self-actualization"]),
        ("Kinh tế", ["business","economics","management"])]
def categories(subjects, vn_author):
    s = " | ".join(subjects or []).lower()
    found = [c for c, keys in CATS if any(k in s for k in keys)]
    if "Thiếu nhi" in found and any(k in s for k in ["classic","literature","romance","love stories","adult"]): found.remove("Thiếu nhi")
    fiction = any(k in s for k in FICTION)
    if fiction:
        found = [c for c in found if c not in ("Lịch sử", "Kỹ năng sống", "Kinh tế")]
    found = found[:2]
    lit = "Văn học Việt Nam" if vn_author else "Văn học nước ngoài"
    if fiction and len(found) < 2: found = found + [lit]
    if not found: found = ["Văn hóa - Xã hội"]
    return found[:2]
SURNAMES = {"Nguyễn","Trần","Lê","Phạm","Hoàng","Huỳnh","Phan","Vũ","Võ","Đặng","Bùi","Đỗ","Hồ","Ngô","Dương","Lý","Trịnh","Mai","Tạ","Đinh","Lâm","Châu","Cao","Đoàn","Lương","Tô","Thái","Trương","Lưu","Hà","Đào","Văn","Toan"}
def vn_name(a):
    a = a.replace("-", " ").strip(". ")
    if a == "Seuss Dr": return "Dr. Seuss"
    parts = a.split()
    if len(parts) >= 2 and parts[-1] in SURNAMES and parts[0] not in SURNAMES:
        parts = [parts[-1]] + parts[:-1]
    return " ".join(parts)
BLACK = ["cộng sản","wikileaks","cộng hòa","tỵ nạn","1954-1975","chủ nghĩa","chú'a","chuyuen","dây chuyện","tư tin","kim-vân-kiêu","truyện ngắn song ngữ","50 sắc thái"]
FICTION = ["fiction","novel","stories","poetry","literature","tales"]
# Gộp các bản tiếng Việt của cùng một tựa (tên + tác giả đầu): ISBN/NXB/năm lấy từ một bản có ISBN,
# ảnh bìa lấy từ bản có ảnh (nhiều bản có ảnh nhưng không ghi ISBN và ngược lại). Chỉ giữ tựa có đủ cả hai.
groups = {}
for f in sorted(glob.glob(src + "/vie_ed_*.json")):
    for w in json.load(open(f))["docs"]:
        for e in w.get("editions", {}).get("docs", []):
            if "vie" not in (e.get("language") or ["vie"]): continue
            title = clean(e.get("title")); authors = [vn_name(a) for a in (clean(x) for x in (w.get("author_name") or [])[:2]) if a]
            if not title or any(b in title.lower() for b in BLACK) or not is_vn(title) or not plausible(title) or not authors or len(title) > 120: continue
            key = (re.sub(r"\W", "", title.lower()), authors[0].lower())
            g = groups.setdefault(key, dict(title=title, authors=authors, subjects=w.get("subject"), cover=None, ed=None))
            isbn = next((i for i in e.get("isbn") or [] if len(i) == 13 and i.isdigit()), None) or next((i for i in e.get("isbn") or [] if len(i) == 10), None)
            if e.get("cover_i") and not g["cover"]: g["cover"] = e["cover_i"]; g["first"] = e
            # Ưu tiên bản vừa có ISBN vừa có ảnh, rồi bản có ISBN và NXB
            if isbn:
                rank = (bool(e.get("cover_i")), bool(publisher(e.get("publisher"))))
                if g["ed"] is None or rank > g["ed"][0]:
                    g["ed"] = (rank, isbn, e)
                    if e.get("cover_i"): g["cover"] = e["cover_i"]
rows, seen_isbn = [], set()
for g in groups.values():
    if not g["cover"]: continue
    if g["ed"]:
        _, isbn, e = g["ed"]
    else:
        # Không bản nào ghi ISBN (thường là sách in trước khi có ISBN ở VN): dùng mã edition Open Library, không bịa ISBN
        e = g["first"]; isbn = e["key"].rsplit("/", 1)[-1]
    if isbn in seen_isbn: continue
    seen_isbn.add(isbn)
    year = next((int(m) for d in (e.get("publish_date") or []) for m in re.findall(r"(19\d\d|20[0-2]\d)", d)), None)
    a0 = g["authors"][0]
    vn_author = is_vn(a0) or a0.split()[0] in ("Nguyễn","Trần","Lê","Phạm","Hoàng","Vũ","Võ","Đặng","Bùi","Đỗ","Hồ","Ngô","Dương","Tô","Nam")
    rows.append(dict(title=g["title"], authors=g["authors"], isbn=isbn, publisher=publisher(e.get("publisher")), year=year,
                     pages=e.get("number_of_pages_median"), cover=f"https://covers.openlibrary.org/b/id/{g['cover']}-L.jpg",
                     categories=categories(g["subjects"], vn_author), source=f"https://openlibrary.org{e['key']}",
                     real_isbn=bool(g["ed"])))
print("usable", len(rows), "vn authors", sum(1 for r in rows if "Văn học Việt Nam" in r["categories"]))
rows.sort(key=lambda r: (not r["real_isbn"], r["publisher"] is None))
EXCLUDE = {"Bảy Heo Trong Nhà", "Đố ai không cười???", "Hướng dẫn sử dụng Photoshop 11 (CS4)"}
TITLE_FIX = {"Harry Potter và Hoàng tyu lai": "Harry Potter và Hoàng tử lai", "Harry Potter & chiếc cốc lửa": "Harry Potter và Chiếc cốc lửa",
             "Đối thoại vớ Mahathir Mohamad": "Đối thoại với Mahathir Mohamad"}
AUTHOR_FIX = {"Văn An Trần": "Trần Văn An", "Bích Hậu Kīều": "Kiều Bích Hậu", "Nguyễn Celia": "Celia Nguyễn",
              "Lâm Thanh Đinh": "Đinh Lâm Thanh", "Robert Baden Powell": "Robert Baden-Powell", "Nguyen Ho": "Hồ Nguyễn",
              "Quán Phùng": "Phùng Quán", "Shi, Yukun": "Thạch Ngọc Côn", "Luo Guanzhong": "La Quán Trung",
              "Jingming Guo": "Quách Kính Minh", "Eryuehe": "Nhị Nguyệt Hà", "Nguyen Trí": "Nguyễn Trí"}
CAT_FIX = {
    "Harry Potter và Tên Tù Nhân Ngục Azkaban": ["Giả tưởng", "Thiếu nhi"], "Kẻ cắp tia chớp": ["Giả tưởng", "Thiếu nhi"],
    "Xa Ngoài Kia Nơi Loài Tôm Hát": ["Trinh thám", "Văn học nước ngoài"], "Hừng đông": ["Giả tưởng", "Lãng mạn"],
    "Chạng vạng": ["Giả tưởng", "Lãng mạn"], "Ếch xanh có bạn mới": ["Thiếu nhi"], "Ếch xanh đang yêu": ["Thiếu nhi"],
    "Phòng trọ ba người": ["Văn học Việt Nam"], "Cảm Ơn Người Lớn": ["Văn học Việt Nam"],
    "Tôi thấy hoa vàng trên cỏ xanh": ["Văn học Việt Nam"], "Bất hạnh là một tài sản": ["Văn học Việt Nam"],
    "Nếu biết trăm năm là hữu hạn": ["Văn học Việt Nam"], "Chúng ta rồi sẽ ổn thôi": ["Văn học Việt Nam", "Kỹ năng sống"],
    "Bản thiết kế vĩ đại": ["Khoa học"], "Dấn Thân": ["Kinh tế", "Tiểu sử - Hồi ký"],
    "Cuốn sách hoàn hảo về ngôn ngữ cơ thể": ["Kỹ năng sống"], "Hẹn em ngày đó": ["Lãng mạn", "Văn học nước ngoài"],
    "Sóng tình phương nam": ["Lãng mạn", "Văn học nước ngoài"], "Chộn rộn xứ người": ["Văn học Việt Nam"],
    "Cỏ quên sầu": ["Văn học Việt Nam"], "Ngọn đèn không tắt": ["Văn học Việt Nam"],
    "Búp bê nhỏ xíu và chàng khổng lồ": ["Văn học Việt Nam"], "Nỗi buồn chưa dứt": ["Văn học Việt Nam"],
    "Chân dung vô hình": ["Văn học Việt Nam"], "Một sàng khôn": ["Kỹ năng sống"], "Dạy con làm giàu": ["Kinh tế"],
    "Dạy trẻ làm việc nhà": ["Kỹ năng sống"], "Phương án 0 tuổi": ["Kỹ năng sống"], "Vầng Trăng Đêm Mưa 1": ["Văn học nước ngoài"],
    "Cô bé ghét sách": ["Thiếu nhi"], "Tũm!": ["Thiếu nhi"], "Hướng đạo sinh": ["Kỹ năng sống"],
    "Quê hương tan rã": ["Văn học nước ngoài"], "Ô sin nhà bộ trưởng": ["Văn học nước ngoài"],
    "Tuổi thơ dữ dội": ["Văn học Việt Nam"], "Sức mạnh của tĩnh lặng": ["Kỹ năng sống"],
    "Chúa tể của những chiếc nhẫn": ["Giả tưởng", "Văn học nước ngoài"], "Harry Potter và Hoàng tử lai": ["Giả tưởng", "Thiếu nhi"],
    "Harry Potter và Chiếc cốc lửa": ["Giả tưởng", "Thiếu nhi"], "Bao Thanh Thiên": ["Trinh thám", "Văn học nước ngoài"],
    "Hầu phi tâm kế": ["Lãng mạn", "Văn học nước ngoài"], "Đối thoại với Mahathir Mohamad": ["Tiểu sử - Hồi ký"],
    "Tiểu thời đại 1.0": ["Lãng mạn", "Văn học nước ngoài"], "Chỉ vì phút giây được gặp em": ["Lãng mạn", "Văn học nước ngoài"],
    "Animorphs - Người hóa thú #2: Vị khách": ["Thiếu nhi", "Giả tưởng"], "Ung Chính hoàng đế": ["Lịch sử", "Văn học nước ngoài"]}
rows = [r for r in rows if r["title"] not in EXCLUDE]
for r in rows:
    r["title"] = TITLE_FIX.get(r["title"], r["title"])
    r["authors"] = [AUTHOR_FIX.get(a, a) for a in r["authors"]]
    if r["title"] in CAT_FIX: r["categories"] = CAT_FIX[r["title"]]
picked, per_author = [], {}
for r in rows:
    a = r["authors"][0]; cap = 6 if a == "Nguyễn Nhật Ánh" else 3
    if per_author.get(a, 0) >= cap: continue
    per_author[a] = per_author.get(a, 0) + 1; picked.append(r)
rows = picked
for r in rows: r.pop("real_isbn", None)
json.dump(rows[:100], open(out, "w"), ensure_ascii=False, indent=1)
print("picked", len(rows), "with cover", sum(1 for r in rows[:100] if r["cover"]), "with publisher", sum(1 for r in rows[:100] if r["publisher"]))
import collections
print(collections.Counter(c for r in rows[:100] for c in r["categories"]).most_common())
for i, r in enumerate(rows[96:100], 96): print(i, r["title"], "|", ", ".join(r["authors"]), "|", r["categories"])
