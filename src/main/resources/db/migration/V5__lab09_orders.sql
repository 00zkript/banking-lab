CREATE TABLE lab09_orders (
    id UUID PRIMARY KEY, customer_id UUID NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK(amount>0), created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE lab09_effects (
    id UUID PRIMARY KEY, event_id UUID NOT NULL, order_id UUID NOT NULL REFERENCES lab09_orders(id),
    consumer_name VARCHAR(32) NOT NULL CHECK(consumer_name IN ('NOTIFICATION','STATISTICS','AUDIT')),
    amount NUMERIC(14,2) NOT NULL CHECK(amount>0), created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX lab09_effects_order_idx ON lab09_effects(order_id);
