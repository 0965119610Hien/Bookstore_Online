-- Phần 3 (Dev 3). Schema "ordering": giỏ hàng, đơn hàng, dòng đơn, lịch sử trạng thái.
-- Theo docs/bookstore.dbml. Cột enum dùng varchar + CHECK (khớp @Enumerated(EnumType.STRING)).
-- Khác dbml: thêm orders.shipper_id (shipper NVBH chọn khi xác nhận) để kiểm tra đúng shipper
-- khi delivery gọi OrderFulfillmentPort và để hiển thị trong hàng đợi đơn.
CREATE SCHEMA IF NOT EXISTS ordering;

-- Mã đơn "DH" + yyMMdd + số thứ tự (vd DH261204000123), sinh trong JpaOrderNumberGenerator.
CREATE SEQUENCE ordering.order_no_seq;

-- ===================== giỏ hàng =====================
CREATE TABLE ordering.carts
(
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL UNIQUE,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE ordering.cart_items
(
    id       UUID PRIMARY KEY,
    cart_id  UUID NOT NULL REFERENCES ordering.carts (id),
    book_id  UUID NOT NULL,
    quantity INT  NOT NULL CHECK (quantity > 0),
    CONSTRAINT uq_cart_items_cart_book UNIQUE (cart_id, book_id)
);

-- ===================== đơn hàng =====================
CREATE TABLE ordering.orders
(
    id               UUID PRIMARY KEY,
    order_no         VARCHAR(20)  NOT NULL UNIQUE,
    customer_id      UUID         NOT NULL,
    status           VARCHAR(20)  NOT NULL
        CHECK (status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED', 'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    payment_method   VARCHAR(20)  NOT NULL DEFAULT 'CASH' CHECK (payment_method IN ('CASH')),
    receiver_name    VARCHAR(150) NOT NULL,
    receiver_phone   VARCHAR(20)  NOT NULL,
    shipping_address VARCHAR(500) NOT NULL, -- ảnh chụp lúc đặt
    subtotal         BIGINT       NOT NULL CHECK (subtotal >= 0),
    shipping_fee     BIGINT       NOT NULL DEFAULT 0 CHECK (shipping_fee >= 0),
    total            BIGINT       NOT NULL, -- số tiền thu COD
    note             VARCHAR(500),
    reason           VARCHAR(500),          -- từ chối/hủy/trả/thất bại
    handled_by       UUID,                  -- NVBH xác nhận/từ chối/hủy/đánh dấu thất bại gần nhất
    shipper_id       UUID,                  -- shipper được chọn khi xác nhận
    placed_at        TIMESTAMPTZ  NOT NULL,
    confirmed_at     TIMESTAMPTZ,
    delivered_at     TIMESTAMPTZ,
    version          INT          NOT NULL DEFAULT 0,
    CONSTRAINT ck_orders_total CHECK (total = subtotal + shipping_fee)
);
CREATE INDEX ix_orders_customer_placed ON ordering.orders (customer_id, placed_at);
CREATE INDEX ix_orders_status_placed ON ordering.orders (status, placed_at);

CREATE TABLE ordering.order_items
(
    id             UUID PRIMARY KEY,
    order_id       UUID         NOT NULL REFERENCES ordering.orders (id),
    book_id        UUID         NOT NULL,
    title_snapshot VARCHAR(255) NOT NULL,
    unit_price     BIGINT       NOT NULL CHECK (unit_price >= 0), -- giá lúc đặt
    quantity       INT          NOT NULL CHECK (quantity > 0),
    line_total     BIGINT       NOT NULL,
    CONSTRAINT ck_order_items_line_total CHECK (line_total = unit_price * quantity)
);
CREATE INDEX ix_order_items_order ON ordering.order_items (order_id);

CREATE TABLE ordering.order_status_history
(
    id          UUID PRIMARY KEY,
    order_id    UUID        NOT NULL REFERENCES ordering.orders (id),
    from_status VARCHAR(20)
        CHECK (from_status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED', 'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    to_status   VARCHAR(20) NOT NULL
        CHECK (to_status IN ('PENDING', 'REJECTED', 'CANCELLED', 'CONFIRMED', 'SHIPPING', 'DELIVERED', 'RETURNED', 'FAILED')),
    actor_id    UUID,
    actor_role  VARCHAR(20) CHECK (actor_role IN ('ADMIN', 'SALES_STAFF', 'CUSTOMER', 'SHIPPER')),
    reason      VARCHAR(500),
    created_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_order_status_history_order ON ordering.order_status_history (order_id);

-- ===================== FK chéo module: CHƯA TẠO =====================
-- identity.accounts và catalog.books chưa có (V1, V3 mới có CREATE SCHEMA), tạo FK bây giờ sẽ làm
-- migration lỗi. Khi V1, V3 đã merge, thêm file mới V<yyyyMMddHHmm>__ordering_cross_module_fk.sql:
--
-- ALTER TABLE ordering.carts                ADD CONSTRAINT fk_carts_user          FOREIGN KEY (user_id)     REFERENCES identity.accounts (id);
-- ALTER TABLE ordering.cart_items           ADD CONSTRAINT fk_cart_items_book     FOREIGN KEY (book_id)     REFERENCES catalog.books (id);
-- ALTER TABLE ordering.orders               ADD CONSTRAINT fk_orders_customer     FOREIGN KEY (customer_id) REFERENCES identity.accounts (id);
-- ALTER TABLE ordering.orders               ADD CONSTRAINT fk_orders_handled_by   FOREIGN KEY (handled_by)  REFERENCES identity.accounts (id);
-- ALTER TABLE ordering.orders               ADD CONSTRAINT fk_orders_shipper      FOREIGN KEY (shipper_id)  REFERENCES identity.accounts (id);
-- ALTER TABLE ordering.order_items          ADD CONSTRAINT fk_order_items_book    FOREIGN KEY (book_id)     REFERENCES catalog.books (id);
-- ALTER TABLE ordering.order_status_history ADD CONSTRAINT fk_status_history_actor FOREIGN KEY (actor_id)   REFERENCES identity.accounts (id);
