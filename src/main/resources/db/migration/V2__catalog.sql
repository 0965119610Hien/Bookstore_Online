-- Phần 2. Schema "catalog". Enum dùng varchar + CHECK để khớp @Enumerated(STRING).
CREATE SCHEMA IF NOT EXISTS catalog;

CREATE TABLE catalog.authors (
    id      uuid         PRIMARY KEY,
    name    varchar(150) NOT NULL,
    bio     text,
    version int          NOT NULL DEFAULT 0
);

CREATE TABLE catalog.publishers (
    id      uuid         PRIMARY KEY,
    name    varchar(150) NOT NULL,
    version int          NOT NULL DEFAULT 0,

    CONSTRAINT uq_publishers_name UNIQUE (name)
);

CREATE TABLE catalog.categories (
    id        uuid         PRIMARY KEY,
    parent_id uuid,
    name      varchar(100) NOT NULL,
    slug      varchar(120) NOT NULL,
    version   int          NOT NULL DEFAULT 0,

    CONSTRAINT uq_categories_slug        UNIQUE (slug),
    CONSTRAINT ck_categories_parent_self CHECK (parent_id <> id),
    CONSTRAINT fk_categories_parent     FOREIGN KEY (parent_id) REFERENCES catalog.categories (id) ON DELETE RESTRICT
);

CREATE TABLE catalog.books (
    id           uuid          PRIMARY KEY,
    isbn         varchar(20)   NOT NULL,
    title        varchar(255)  NOT NULL,
    slug         varchar(280)  NOT NULL,
    description  text,
    price        bigint        NOT NULL,
    cover_url    varchar(500),
    publisher_id uuid,
    publish_year smallint,
    pages        int,
    status       varchar(20)   NOT NULL DEFAULT 'ACTIVE',
    rating_avg   numeric(2, 1) NOT NULL DEFAULT 0,
    rating_count int           NOT NULL DEFAULT 0,
    created_at   timestamptz   NOT NULL,
    updated_at   timestamptz   NOT NULL,
    version      int           NOT NULL DEFAULT 0,

    CONSTRAINT uq_books_isbn         UNIQUE (isbn),
    CONSTRAINT uq_books_slug         UNIQUE (slug),
    CONSTRAINT ck_books_price        CHECK (price > 0),
    CONSTRAINT ck_books_status       CHECK (status IN ('ACTIVE', 'HIDDEN')),
    CONSTRAINT ck_books_rating_avg   CHECK (rating_avg BETWEEN 0 AND 5),
    CONSTRAINT ck_books_rating_count CHECK (rating_count >= 0),
    CONSTRAINT fk_books_publisher    FOREIGN KEY (publisher_id) REFERENCES catalog.publishers (id) ON DELETE RESTRICT
);

CREATE INDEX ix_books_title ON catalog.books (title);

CREATE TABLE catalog.book_authors (
    book_id   uuid NOT NULL,
    author_id uuid NOT NULL,

    CONSTRAINT pk_book_authors        PRIMARY KEY (book_id, author_id),
    CONSTRAINT fk_book_authors_book   FOREIGN KEY (book_id)   REFERENCES catalog.books (id)   ON DELETE RESTRICT,
    CONSTRAINT fk_book_authors_author FOREIGN KEY (author_id) REFERENCES catalog.authors (id) ON DELETE RESTRICT
);

CREATE TABLE catalog.book_categories (
    book_id     uuid NOT NULL,
    category_id uuid NOT NULL,

    CONSTRAINT pk_book_categories          PRIMARY KEY (book_id, category_id),
    CONSTRAINT fk_book_categories_book     FOREIGN KEY (book_id)     REFERENCES catalog.books (id)      ON DELETE RESTRICT,
    CONSTRAINT fk_book_categories_category FOREIGN KEY (category_id) REFERENCES catalog.categories (id) ON DELETE RESTRICT
);
