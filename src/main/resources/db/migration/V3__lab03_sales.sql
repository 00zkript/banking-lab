CREATE TABLE lab03_products (
    id UUID PRIMARY KEY, sku VARCHAR(64) NOT NULL,
    price NUMERIC(14,2) NOT NULL CHECK (price >= 0), stock INTEGER NOT NULL CHECK (stock >= 0)
);
CREATE TABLE lab03_sales (
    id UUID PRIMARY KEY, status VARCHAR(16) NOT NULL CHECK (status IN ('COMPLETED','CANCELLED')),
    total NUMERIC(22,2) NOT NULL CHECK (total >= 0), created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE lab03_sale_lines (
    id UUID PRIMARY KEY, sale_id UUID NOT NULL REFERENCES lab03_sales(id),
    product_id UUID NOT NULL REFERENCES lab03_products(id), quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(14,2) NOT NULL CHECK (unit_price >= 0),
    line_total NUMERIC(22,2) NOT NULL CHECK (line_total = unit_price * quantity),
    UNIQUE (sale_id, product_id)
);
CREATE TABLE lab03_movements (
    id UUID PRIMARY KEY, sale_id UUID NOT NULL REFERENCES lab03_sales(id),
    product_id UUID NOT NULL REFERENCES lab03_products(id), delta INTEGER NOT NULL CHECK (delta <> 0),
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('SALE','CANCELLATION')), created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (sale_id, product_id, kind),
    CHECK ((kind='SALE' AND delta<0) OR (kind='CANCELLATION' AND delta>0))
);
CREATE INDEX lab03_lines_sale_idx ON lab03_sale_lines(sale_id);
