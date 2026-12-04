-- Phần 3 (Dev 3). Schema "ordering": giỏ hàng, đơn hàng, dòng đơn, lịch sử trạng thái.
-- Nguồn: docs/bookstore.dbml. Enum dùng varchar + CHECK để khớp @Enumerated(STRING).
-- FK chéo module chỉ trỏ tới module có số phiên bản nhỏ hơn: identity (V1) đã có; catalog (V3) xem cuối file.
-- Khác dbml ban đầu (đã cập nhật dbml):
--   orders.shipper_id: shipper NVBH chọn khi xác nhận, để kiểm tra đúng shipper khi delivery gọi OrderFulfillmentPort.
--   carts.version: giỏ là aggregate root, hai tab cùng sửa giỏ thì bản lưu sau bị từ chối thay vì ghi đè.
CREATE SCHEMA IF NOT EXISTS ordering;

-- Mã đơn "DH" + yyMMdd + số thứ tự (vd DH261204000123), sinh trong JpaOrderNumberGenerator.
CREATE SEQUENCE ordering.order_no_seq;

-- ===================== giỏ hàng =====================
CREATE TABLE ordering.carts (
    id         uuid        PRIMARY KEY,
    user_id    uuid        NOT NULL,
    updated_at timestamptz NOT NULL,
    version    int         NOT NULL DEFAULT 0,
    CONSTRAINT uq_carts_user UNIQUE (user_id),
    CONSTRAINT fk_carts_user FOREIGN KEY (user_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

-- Dòng giỏ thuộc aggregate Cart (cascade), không có version riêng. Giỏ không lưu giá: luôn hiện giá hiện tại.
CREATE TABLE ordering.cart_items (
    id       uuid PRIMARY KEY,
    cart_id  uuid NOT NULL,
    book_id  uuid NOT NULL,
    quantity int  NOT NULL,
    CONSTRAINT uq_cart_items_cart_book UNIQUE (cart_id, book_id),
    CONSTRAINT ck_cart_items_quantity  CHECK (quantity BETWEEN 1 AND 10), -- tối đa 10 cuốn/đầu sách (Limits.MAX_QUANTITY_PER_BOOK)
    CONSTRAINT fk_cart_items_cart      FOREIGN KEY (cart_id) REFERENCES ordering.carts (id) ON DELETE RESTRICT
);

-- ===================== đơn hàng =====================
CREATE TABLE ordering.orders (
    id               uuid         PRIMARY KEY,
    order_no         varchar(20)  NOT NULL,
    customer_id      uuid         NOT NULL,
    status           varchar(20)  NOT NULL,
    payment_method   varchar(20)  NOT NULL DEFAULT 'CASH',
    receiver_name    varchar(150) NOT NULL,
    receiver_phone   varchar(20)  NOT NULL,
    shipping_address varchar(500) NOT NULL,           -- ảnh chụp lúc đặt
    subtotal         bigint       NOT NULL,
    shipping_fee     bigint       NOT NULL DEFAULT 0,
    total            bigint       NOT NULL,           -- số tiền thu COD
    note             varchar(500),
    reason           varchar(500),                    -- từ chối/hủy/trả/thất bại
    handled_by       uuid,                            -- NVBH xác nhận/từ chối/hủy/đánh dấu thất bại gần nhất
    shipper_id       uuid,                            -- shipper được chọn khi xác nhận
    placed_at        timestamptz  NOT NULL,
    confirmed_at     timestamptz,
    delivered_at     timestamptz,
    version          int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_orders_order_no      UNIQUE (order_no),
    CONSTRAINT ck_orders_status        CHECK (status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED',
                                                         'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    CONSTRAINT ck_orders_payment       CHECK (payment_method IN ('CASH')),
    CONSTRAINT ck_orders_amounts       CHECK (subtotal >= 0 AND shipping_fee >= 0),
    CONSTRAINT ck_orders_total         CHECK (total = subtotal + shipping_fee),
    CONSTRAINT ck_orders_shipper       CHECK (shipper_id IS NOT NULL OR status IN ('PENDING', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_orders_delivered_at  CHECK (delivered_at IS NOT NULL OR status <> 'DELIVERED'),
    CONSTRAINT fk_orders_customer      FOREIGN KEY (customer_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_orders_handled_by    FOREIGN KEY (handled_by)  REFERENCES identity.accounts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_orders_shipper       FOREIGN KEY (shipper_id)  REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

-- "Đơn của tôi" và hàng đợi NVBH (lọc trạng thái), mới nhất trước
CREATE INDEX ix_orders_customer_placed ON ordering.orders (customer_id, placed_at);
CREATE INDEX ix_orders_status_placed   ON ordering.orders (status, placed_at);
-- Doanh thu, sách bán chạy (OrderStatsPort): chỉ đơn đã giao, theo ngày giao
CREATE INDEX ix_orders_delivered_at    ON ordering.orders (delivered_at) WHERE status = 'DELIVERED';

-- Dòng đơn thuộc aggregate Order: tên và giá là ảnh chụp lúc đặt.
CREATE TABLE ordering.order_items (
    id             uuid         PRIMARY KEY,
    order_id       uuid         NOT NULL,
    book_id        uuid         NOT NULL,
    title_snapshot varchar(255) NOT NULL,
    unit_price     bigint       NOT NULL,             -- giá lúc đặt
    quantity       int          NOT NULL,
    line_total     bigint       NOT NULL,
    CONSTRAINT uq_order_items_order_book UNIQUE (order_id, book_id), -- mỗi sách một dòng
    CONSTRAINT ck_order_items_unit_price CHECK (unit_price >= 0),
    CONSTRAINT ck_order_items_quantity   CHECK (quantity BETWEEN 1 AND 10),
    CONSTRAINT ck_order_items_line_total CHECK (line_total = unit_price * quantity),
    CONSTRAINT fk_order_items_order      FOREIGN KEY (order_id) REFERENCES ordering.orders (id) ON DELETE RESTRICT
);
-- (order_id, book_id) unique cũng phục vụ tìm dòng theo đơn, không cần index order_id riêng.

CREATE TABLE ordering.order_status_history (
    id          uuid        PRIMARY KEY,
    order_id    uuid        NOT NULL,
    from_status varchar(20),                          -- null: lúc đặt đơn
    to_status   varchar(20) NOT NULL,
    actor_id    uuid,
    actor_role  varchar(20),
    reason      varchar(500),
    created_at  timestamptz NOT NULL,
    CONSTRAINT ck_status_history_from  CHECK (from_status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED',
                                                               'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    CONSTRAINT ck_status_history_to    CHECK (to_status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED',
                                                             'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    CONSTRAINT ck_status_history_role  CHECK (actor_role IN ('ADMIN', 'SALES_STAFF', 'CUSTOMER', 'SHIPPER')),
    CONSTRAINT fk_status_history_order FOREIGN KEY (order_id) REFERENCES ordering.orders (id)    ON DELETE RESTRICT,
    CONSTRAINT fk_status_history_actor FOREIGN KEY (actor_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

CREATE INDEX ix_status_history_order ON ordering.order_status_history (order_id);

-- ===================== FK sang catalog.books: CHƯA BẬT =====================
-- V3 chưa có bảng catalog.books, và trong lúc chờ ordering dùng sách giả (FakeBookQueryAdapter) không có trong
-- bảng đó. Khi Dev 2 đã có catalog.books và đã xóa FakeBookQueryAdapter, bỏ comment hai dòng dưới (ngay trong file này).
-- ALTER TABLE ordering.cart_items  ADD CONSTRAINT fk_cart_items_book  FOREIGN KEY (book_id) REFERENCES catalog.books (id) ON DELETE RESTRICT;
-- ALTER TABLE ordering.order_items ADD CONSTRAINT fk_order_items_book FOREIGN KEY (book_id) REFERENCES catalog.books (id) ON DELETE RESTRICT;
