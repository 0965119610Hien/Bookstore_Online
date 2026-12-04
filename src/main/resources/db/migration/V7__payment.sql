-- Phần 4 (Dev 4). Schema "payment": khoản thu tiền mặt (COD) của từng đơn.
-- Nguồn: docs/bookstore.dbml. Enum dùng varchar + CHECK để khớp @Enumerated(STRING).
-- FK chéo module chỉ trỏ tới module có số phiên bản nhỏ hơn: identity (V1), ordering (V4).
-- Khác dbml ban đầu (đã cập nhật dbml):
--   order_no: ảnh chụp mã đơn từ OrderConfirmed, để NVBH thấy mã đơn mà không cần gọi ordering.
--   created_at: lúc tạo khoản thu (đơn được xác nhận).
--   version: CashPayment là aggregate root (hai NVBH cùng xác nhận nộp tiền thì bản sau bị từ chối).
CREATE SCHEMA IF NOT EXISTS payment;

-- Mỗi đơn đã xác nhận có đúng một khoản thu. Tạo khi payment nghe OrderConfirmed.
-- PENDING → COLLECTED (OrderDelivered) | VOIDED (hủy/trả/thất bại);  COLLECTED → REMITTED (NVBH xác nhận nhận tiền).
CREATE TABLE payment.cash_payments (
    id           uuid        PRIMARY KEY,
    order_id     uuid        NOT NULL,
    order_no     varchar(20) NOT NULL,
    amount       bigint      NOT NULL,                -- số tiền COD = tổng đơn (VND)
    method       varchar(20) NOT NULL DEFAULT 'CASH',
    status       varchar(20) NOT NULL DEFAULT 'PENDING',
    collected_by uuid,                                -- shipper thu
    collected_at timestamptz,
    remitted_to  uuid,                                -- NVBH/Admin nhận tiền shipper nộp về
    remitted_at  timestamptz,
    voided_at    timestamptz,
    created_at   timestamptz NOT NULL,
    version      int         NOT NULL DEFAULT 0,
    CONSTRAINT uq_cash_payments_order     UNIQUE (order_id),
    CONSTRAINT ck_cash_payments_method    CHECK (method IN ('CASH')),
    CONSTRAINT ck_cash_payments_status    CHECK (status IN ('PENDING', 'COLLECTED', 'REMITTED', 'VOIDED')),
    CONSTRAINT ck_cash_payments_amount    CHECK (amount >= 0),
    CONSTRAINT ck_cash_payments_collected CHECK (status NOT IN ('COLLECTED', 'REMITTED')
                                                 OR (collected_by IS NOT NULL AND collected_at IS NOT NULL)),
    CONSTRAINT ck_cash_payments_remitted  CHECK (status <> 'REMITTED' OR (remitted_to IS NOT NULL AND remitted_at IS NOT NULL)),
    CONSTRAINT ck_cash_payments_voided    CHECK (status <> 'VOIDED' OR voided_at IS NOT NULL),
    CONSTRAINT fk_cash_payments_order     FOREIGN KEY (order_id)     REFERENCES ordering.orders (id)    ON DELETE RESTRICT,
    CONSTRAINT fk_cash_payments_collector FOREIGN KEY (collected_by) REFERENCES identity.accounts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_cash_payments_remitted  FOREIGN KEY (remitted_to)  REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

-- Tiền shipper đang giữ (COLLECTED theo shipper), cho trang NVBH và CashStatsPort.
CREATE INDEX ix_cash_payments_collector_status ON payment.cash_payments (collected_by, status);
-- Danh sách theo trạng thái, mới nhất trước.
CREATE INDEX ix_cash_payments_status_created   ON payment.cash_payments (status, created_at);
-- Tiền đã nộp về trong khoảng thời gian (dashboard).
CREATE INDEX ix_cash_payments_remitted_at      ON payment.cash_payments (remitted_at) WHERE status = 'REMITTED';
