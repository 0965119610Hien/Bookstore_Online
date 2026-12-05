-- Cập nhật một lần cho DB dev đã có V3/V5/V8 từ bản cũ.
-- Chạy bằng psql -v ON_ERROR_STOP=1 -1 -f <file> để rollback toàn bộ nếu lỗi.

ALTER TABLE catalog.authors ADD COLUMN version int NOT NULL DEFAULT 0;
ALTER TABLE catalog.publishers ADD COLUMN version int NOT NULL DEFAULT 0;
ALTER TABLE catalog.categories
    ADD COLUMN version int NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_categories_parent_self CHECK (parent_id <> id);

ALTER TABLE inventory.stock_movements DROP CONSTRAINT ck_stock_movements_type;
ALTER TABLE inventory.stock_reservations ADD COLUMN restocked_at timestamptz;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM inventory.stock_movements WHERE type = 'ADJUST') THEN
        RAISE EXCEPTION 'Các dòng ADJUST cũ cần xác định chiều tăng/giảm trước khi cập nhật.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM inventory.stock_movements AS movement
        LEFT JOIN inventory.stock_reservations AS reservation
            ON movement.reference_type = 'ORDER'
            AND movement.reference_id = reservation.order_id::text
            AND movement.book_id = reservation.book_id
            AND movement.quantity = reservation.quantity
            AND reservation.status = 'COMMITTED'
        WHERE movement.type = 'RETURN_IN'
        GROUP BY reservation.id
        HAVING reservation.id IS NULL OR count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Có dòng RETURN_IN cũ thiếu lượt giữ chỗ khớp hoặc hoàn nhiều lần; cần đối soát trước khi cập nhật.';
    END IF;
END;
$$;

-- Giữ dấu vết hoàn kho cũ nếu có một bản ghi khớp đúng đơn, sách và số lượng.
UPDATE inventory.stock_reservations AS reservation
SET restocked_at = movement.created_at
FROM inventory.stock_movements AS movement
WHERE movement.type = 'RETURN_IN'
    AND movement.reference_type = 'ORDER'
    AND movement.reference_id = reservation.order_id::text
    AND movement.book_id = reservation.book_id
    AND movement.quantity = reservation.quantity
    AND reservation.status = 'COMMITTED';

ALTER TABLE inventory.stock_reservations
    ADD CONSTRAINT ck_stock_reservations_restocked CHECK (restocked_at IS NULL OR status = 'COMMITTED');

ALTER TABLE inventory.stock_movements
    ADD CONSTRAINT ck_stock_movements_type CHECK (type IN (
        'IMPORT', 'SALE_OUT', 'RETURN_IN', 'MANUAL_OUT', 'ADJUST_IN', 'ADJUST_OUT'
    ));
