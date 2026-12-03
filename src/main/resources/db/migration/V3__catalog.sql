-- Phần 2. Schema "catalog". Chuyển bảng từ docs/bookstore.dbml (Table catalog.*) sang SQL.
-- FK chéo module cho phép trỏ tới bảng của module có số phiên bản nhỏ hơn.
CREATE SCHEMA IF NOT EXISTS catalog;
