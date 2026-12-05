-- Phần 2. Schema "review". Phụ thuộc identity (V0), catalog (V2) và ordering (V3).
CREATE SCHEMA IF NOT EXISTS review;

CREATE TABLE review.reviews (
    id            uuid         PRIMARY KEY,
    book_id       uuid         NOT NULL,
    user_id       uuid         NOT NULL,
    order_item_id uuid         NOT NULL,
    rating        smallint     NOT NULL,
    comment       text,
    status        varchar(20)  NOT NULL DEFAULT 'VISIBLE',
    hidden_by     uuid,
    hidden_reason varchar(500),
    hidden_at     timestamptz,
    created_at    timestamptz  NOT NULL,
    updated_at    timestamptz  NOT NULL,
    version       int          NOT NULL DEFAULT 0,

    CONSTRAINT uq_reviews_order_item   UNIQUE (order_item_id),
    CONSTRAINT ck_reviews_rating       CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_status       CHECK (status IN ('VISIBLE', 'HIDDEN')),
    CONSTRAINT ck_reviews_hidden_state CHECK (
        (status = 'VISIBLE' AND hidden_by IS NULL AND hidden_reason IS NULL AND hidden_at IS NULL)
        OR (status = 'HIDDEN' AND hidden_by IS NOT NULL AND hidden_reason IS NOT NULL
            AND btrim(hidden_reason) <> '' AND hidden_at IS NOT NULL)
    ),
    CONSTRAINT fk_reviews_book       FOREIGN KEY (book_id)       REFERENCES catalog.books (id)        ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_user       FOREIGN KEY (user_id)       REFERENCES identity.accounts (id)    ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_order_item FOREIGN KEY (order_item_id) REFERENCES ordering.order_items (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_hidden_by  FOREIGN KEY (hidden_by)     REFERENCES identity.accounts (id)    ON DELETE RESTRICT
);

CREATE INDEX ix_reviews_book_created ON review.reviews (book_id, created_at);
