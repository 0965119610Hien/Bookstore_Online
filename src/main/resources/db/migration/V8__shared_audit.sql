-- Phần 1 (Dev 1). Schema "shared": nhật ký thao tác (chỉ thêm, không sửa/xóa)
-- và bảng của Event Publication Registry (Spring Modulith).
CREATE SCHEMA IF NOT EXISTS shared;

CREATE TABLE shared.audit_logs (
    id         uuid        PRIMARY KEY,
    actor_id   uuid,                              -- null: hệ thống tự làm
    action     varchar(60) NOT NULL,              -- vd ACCOUNT_LOCKED, ROLE_CHANGED
    entity     varchar(60) NOT NULL,              -- vd Account
    entity_id  varchar(64),
    payload    jsonb,
    created_at timestamptz NOT NULL,
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

CREATE INDEX ix_audit_logs_entity  ON shared.audit_logs (entity, entity_id);
CREATE INDEX ix_audit_logs_created ON shared.audit_logs (created_at);

-- spring-modulith-starter-jpa bắt buộc có bảng này (ddl-auto: validate không tự tạo).
-- Đặt ở schema mặc định (public). Cấu trúc theo Spring Modulith 1.3.
CREATE TABLE IF NOT EXISTS public.event_publication (
    id               uuid        NOT NULL,
    listener_id      text        NOT NULL,
    event_type       text        NOT NULL,
    serialized_event text        NOT NULL,
    publication_date timestamptz NOT NULL,
    completion_date  timestamptz,
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS ix_event_publication_incomplete
    ON public.event_publication (publication_date) WHERE completion_date IS NULL;
