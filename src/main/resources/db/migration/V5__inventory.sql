-- Phần 2. Schema "inventory". Chuyển bảng từ docs/bookstore.dbml (Table inventory.*) sang SQL.
-- FK chéo module cho phép trỏ tới bảng của module có số phiên bản nhỏ hơn.
-- TODO: thêm CHECK (on_hand >= reserved AND reserved >= 0) cho inventory.stock_items
CREATE SCHEMA IF NOT EXISTS inventory;
