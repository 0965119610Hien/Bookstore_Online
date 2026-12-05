-- Phần 2. Schema "inventory". Phụ thuộc identity (V1), catalog (V3) và ordering (V4).
CREATE SCHEMA IF NOT EXISTS inventory;

CREATE TABLE inventory.stock_items (
    book_id    uuid        PRIMARY KEY,
    on_hand    int         NOT NULL DEFAULT 0,
    reserved   int         NOT NULL DEFAULT 0,
    version    int         NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL,

    CONSTRAINT ck_stock_items_quantities CHECK (on_hand >= reserved AND reserved >= 0),
    CONSTRAINT fk_stock_items_book       FOREIGN KEY (book_id) REFERENCES catalog.books (id) ON DELETE RESTRICT
);

CREATE TABLE inventory.stock_reservations (
    id           uuid        PRIMARY KEY,
    order_id     uuid        NOT NULL,
    book_id      uuid        NOT NULL,
    quantity     int         NOT NULL,
    status       varchar(20) NOT NULL DEFAULT 'HELD',
    created_at   timestamptz NOT NULL,
    restocked_at timestamptz,

    CONSTRAINT uq_stock_reservations_order_book UNIQUE (order_id, book_id),
    CONSTRAINT ck_stock_reservations_quantity   CHECK (quantity > 0),
    CONSTRAINT ck_stock_reservations_status     CHECK (status IN ('HELD', 'COMMITTED', 'RELEASED')),
    CONSTRAINT ck_stock_reservations_restocked  CHECK (restocked_at IS NULL OR status = 'COMMITTED'),
    CONSTRAINT fk_stock_reservations_order      FOREIGN KEY (order_id) REFERENCES ordering.orders (id)           ON DELETE RESTRICT,
    CONSTRAINT fk_stock_reservations_stock_item FOREIGN KEY (book_id)  REFERENCES inventory.stock_items (book_id) ON DELETE RESTRICT
);

-- Sổ biến động chỉ thêm. Kiểu và số lượng theo hợp đồng trong bookstore.dbml.
CREATE TABLE inventory.stock_movements (
    id             uuid         PRIMARY KEY,
    book_id        uuid         NOT NULL,
    type           varchar(20)  NOT NULL,
    quantity       int          NOT NULL,
    reference_type varchar(30),
    reference_id   varchar(64),
    note           varchar(255),
    created_by     uuid,
    created_at     timestamptz  NOT NULL,

    CONSTRAINT ck_stock_movements_type       CHECK (type IN (
        'IMPORT', 'SALE_OUT', 'RETURN_IN', 'MANUAL_OUT', 'ADJUST_IN', 'ADJUST_OUT'
    )),
    CONSTRAINT ck_stock_movements_quantity   CHECK (quantity > 0),
    CONSTRAINT ck_stock_movements_reference  CHECK (reference_type IN ('ORDER', 'SUPPLIER_RECEIPT', 'MANUAL')),
    CONSTRAINT fk_stock_movements_stock_item FOREIGN KEY (book_id)    REFERENCES inventory.stock_items (book_id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_actor      FOREIGN KEY (created_by) REFERENCES identity.accounts (id)          ON DELETE RESTRICT
);

CREATE INDEX ix_stock_movements_book_created ON inventory.stock_movements (book_id, created_at);
