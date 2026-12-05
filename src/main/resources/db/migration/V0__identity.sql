-- Phần 1 (Dev 1). Schema "identity": tài khoản đăng nhập và refresh token.
-- Nguồn: docs/bookstore.dbml. Enum dùng varchar + CHECK để khớp @Enumerated(STRING).
CREATE SCHEMA IF NOT EXISTS identity;

CREATE TABLE identity.accounts (
    id            uuid         PRIMARY KEY,
    email         varchar(255) NOT NULL,          -- luôn lưu chữ thường (chuẩn hóa ở domain)
    password_hash varchar(100) NOT NULL,          -- bcrypt
    role          varchar(20)  NOT NULL,
    status        varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    timestamptz  NOT NULL,
    updated_at    timestamptz  NOT NULL,
    version       int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_accounts_email  UNIQUE (email),
    CONSTRAINT ck_accounts_role   CHECK (role IN ('ADMIN', 'SALES_STAFF', 'CUSTOMER', 'SHIPPER')),
    CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'LOCKED'))
);

-- Phục vụ AccountQueryPort.listShippers() và lọc danh sách của Admin
CREATE INDEX ix_accounts_role_status ON identity.accounts (role, status);

CREATE TABLE identity.refresh_tokens (
    id          uuid         PRIMARY KEY,
    account_id  uuid         NOT NULL,
    token_hash  varchar(64)  NOT NULL,            -- SHA-256 (hex) của token, không lưu token gốc
    expires_at  timestamptz  NOT NULL,
    revoked_at  timestamptz,                      -- khác null: đã thu hồi hoặc đã bị xoay vòng
    replaced_by uuid,                             -- token mới khi xoay vòng
    user_agent  varchar(255),
    created_at  timestamptz  NOT NULL,
    version     int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_refresh_tokens_hash  UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_account  FOREIGN KEY (account_id)  REFERENCES identity.accounts (id)       ON DELETE RESTRICT,
    CONSTRAINT fk_refresh_tokens_replaced FOREIGN KEY (replaced_by) REFERENCES identity.refresh_tokens (id) ON DELETE RESTRICT
);

CREATE INDEX ix_refresh_tokens_account ON identity.refresh_tokens (account_id);
