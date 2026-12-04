-- Phần 4 (Dev 4). Schema "delivery": chuyến giao hàng COD của shipper.
-- Nguồn: docs/bookstore.dbml. Enum dùng varchar + CHECK để khớp @Enumerated(STRING).
-- FK chéo module chỉ trỏ tới module có số phiên bản nhỏ hơn: identity (V1), ordering (V4).
-- Khác dbml ban đầu (đã cập nhật dbml):
--   order_no: ảnh chụp mã đơn từ OrderConfirmed, để shipper thấy mã đơn mà không cần gọi ordering.
--   reason (thay return_reason): lý do khách trả (shipper ghi), hoặc lý do thất bại/hủy nhận từ sự kiện của ordering.
--   picked_up_at, closed_at: mốc shipper nhận hàng và mốc kết thúc (RETURNED/FAILED/CANCELLED).
--   version: Delivery là aggregate root (optimistic lock).
CREATE SCHEMA IF NOT EXISTS delivery;

-- Một đơn đã xác nhận có đúng một chuyến giao. Tạo khi delivery nghe OrderConfirmed.
-- AWAITING_PICKUP → IN_TRANSIT | CANCELLED;  IN_TRANSIT → DELIVERED | RETURNED | FAILED.
CREATE TABLE delivery.deliveries (
    id             uuid         PRIMARY KEY,
    order_id       uuid         NOT NULL,
    order_no       varchar(20)  NOT NULL,
    shipper_id     uuid         NOT NULL,             -- shipper NVBH chọn khi xác nhận đơn
    status         varchar(20)  NOT NULL DEFAULT 'AWAITING_PICKUP',
    receiver_name  varchar(150) NOT NULL,
    receiver_phone varchar(20)  NOT NULL,
    address        varchar(500) NOT NULL,             -- ảnh chụp địa chỉ giao trong đơn
    cod_amount     bigint       NOT NULL,             -- số tiền shipper phải thu (VND)
    reason         varchar(500),                      -- khách trả / thất bại / hủy
    assigned_at    timestamptz  NOT NULL,             -- lúc đơn được xác nhận và giao cho shipper
    picked_up_at   timestamptz,
    delivered_at   timestamptz,
    closed_at      timestamptz,
    version        int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_deliveries_order         UNIQUE (order_id),
    CONSTRAINT ck_deliveries_status        CHECK (status IN ('AWAITING_PICKUP', 'IN_TRANSIT', 'DELIVERED',
                                                             'RETURNED', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_deliveries_cod_amount    CHECK (cod_amount >= 0),
    CONSTRAINT ck_deliveries_return_reason CHECK (status <> 'RETURNED' OR reason IS NOT NULL),
    CONSTRAINT ck_deliveries_picked_up_at  CHECK (status IN ('AWAITING_PICKUP', 'CANCELLED') OR picked_up_at IS NOT NULL),
    CONSTRAINT ck_deliveries_delivered_at  CHECK (status <> 'DELIVERED' OR delivered_at IS NOT NULL),
    CONSTRAINT ck_deliveries_closed_at     CHECK (status NOT IN ('RETURNED', 'FAILED', 'CANCELLED') OR closed_at IS NOT NULL),
    CONSTRAINT fk_deliveries_order         FOREIGN KEY (order_id)   REFERENCES ordering.orders (id)    ON DELETE RESTRICT,
    CONSTRAINT fk_deliveries_shipper       FOREIGN KEY (shipper_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

-- "Đơn được giao" của shipper, lọc trạng thái, mới giao trước.
CREATE INDEX ix_deliveries_shipper_status ON delivery.deliveries (shipper_id, status, assigned_at);
