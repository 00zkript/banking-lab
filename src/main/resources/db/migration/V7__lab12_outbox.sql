CREATE TABLE lab12_products (
    id UUID PRIMARY KEY, sku VARCHAR(64) NOT NULL UNIQUE,
    price NUMERIC(14,2) NOT NULL CHECK(price>=0), stock INTEGER NOT NULL CHECK(stock>=0)
);
CREATE TABLE lab12_sales (
    id UUID PRIMARY KEY, total NUMERIC(22,2) NOT NULL CHECK(total>=0), created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE lab12_lines (
    sale_id UUID NOT NULL REFERENCES lab12_sales(id), product_id UUID NOT NULL REFERENCES lab12_products(id),
    quantity INTEGER NOT NULL CHECK(quantity>0), unit_price NUMERIC(14,2) NOT NULL CHECK(unit_price>=0),
    PRIMARY KEY(sale_id,product_id)
);
CREATE TABLE lab12_movements (
    sale_id UUID NOT NULL REFERENCES lab12_sales(id), product_id UUID NOT NULL REFERENCES lab12_products(id),
    delta INTEGER NOT NULL CHECK(delta<0), created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(sale_id,product_id)
);
CREATE TABLE lab12_outbox (
    id UUID PRIMARY KEY, aggregate_id UUID NOT NULL REFERENCES lab12_sales(id), payload TEXT NOT NULL,
    state VARCHAR(16) NOT NULL CHECK(state IN ('PENDING','IN_FLIGHT','SENT')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK(attempts>=0), available_at TIMESTAMPTZ NOT NULL,
    lease_token UUID, lease_until TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL,
    sent_at TIMESTAMPTZ, last_error VARCHAR(128),
    CHECK((state='IN_FLIGHT') = (lease_token IS NOT NULL AND lease_until IS NOT NULL)),
    CHECK((state='SENT') = (sent_at IS NOT NULL))
);
CREATE INDEX lab12_outbox_pending ON lab12_outbox(available_at,created_at) WHERE state='PENDING';
CREATE INDEX lab12_outbox_leases ON lab12_outbox(lease_until) WHERE state='IN_FLIGHT';
CREATE TABLE lab12_inbox (
    consumer_id VARCHAR(128) NOT NULL, event_id UUID NOT NULL, processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(consumer_id,event_id)
);
CREATE TABLE lab12_effects (
    consumer_id VARCHAR(128) NOT NULL, event_id UUID NOT NULL, sale_id UUID NOT NULL,
    amount NUMERIC(22,2) NOT NULL CHECK(amount>=0), created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(consumer_id,event_id),
    FOREIGN KEY(consumer_id,event_id) REFERENCES lab12_inbox(consumer_id,event_id)
);
