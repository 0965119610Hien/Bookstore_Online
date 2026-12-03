-- Phần 1. Schema "identity". Chuyển bảng từ docs/bookstore.dbml (Table identity.*) sang SQL.
-- FK chéo module cho phép trỏ tới bảng của module có số phiên bản nhỏ hơn.
CREATE SCHEMA IF NOT EXISTS identity;
