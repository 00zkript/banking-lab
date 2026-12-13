CREATE TABLE lab01_products (
    id UUID PRIMARY KEY,
    sku VARCHAR(64) NOT NULL,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(2000),
    price NUMERIC(14,2) NOT NULL CHECK (price >= 0),
    currency VARCHAR(3) NOT NULL CHECK (currency = 'PEN'),
    stock INTEGER NOT NULL CHECK (stock >= 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT lab01_products_sku_key UNIQUE (sku),
    CHECK (sku ~ '^[A-Z0-9][A-Z0-9_-]{0,63}$'),
    CHECK (length(trim(name)) > 0)
);
