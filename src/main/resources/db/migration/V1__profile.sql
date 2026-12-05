-- Phần 1 (Dev 1). Schema "profile": hồ sơ người dùng và sổ địa chỉ.
-- user_profiles.id là khóa nội bộ; các module khác tham chiếu người dùng bằng account_id.
CREATE SCHEMA IF NOT EXISTS profile;

CREATE TABLE profile.user_profiles (
    id         uuid         PRIMARY KEY,
    account_id uuid         NOT NULL,
    full_name  varchar(150) NOT NULL,
    phone      varchar(20),
    birthday   date,
    avatar_url varchar(500),
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    version    int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_user_profiles_account UNIQUE (account_id),
    CONSTRAINT fk_user_profiles_account FOREIGN KEY (account_id) REFERENCES identity.accounts (id) ON DELETE RESTRICT
);

-- Địa chỉ thuộc aggregate UserProfile (cascade), nên không có cột version riêng.
CREATE TABLE profile.addresses (
    id             uuid         PRIMARY KEY,
    profile_id     uuid         NOT NULL,
    receiver_name  varchar(150) NOT NULL,
    receiver_phone varchar(20)  NOT NULL,
    province       varchar(100) NOT NULL,
    district       varchar(100) NOT NULL,
    ward           varchar(100) NOT NULL,
    street         varchar(255) NOT NULL,
    is_default     boolean      NOT NULL DEFAULT false,
    CONSTRAINT fk_addresses_profile FOREIGN KEY (profile_id) REFERENCES profile.user_profiles (id) ON DELETE RESTRICT
);

CREATE INDEX ix_addresses_profile ON profile.addresses (profile_id);

-- Mỗi hồ sơ có tối đa một địa chỉ mặc định
CREATE UNIQUE INDEX uq_addresses_one_default ON profile.addresses (profile_id) WHERE is_default;
