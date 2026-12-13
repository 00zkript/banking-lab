CREATE TABLE lab04_claims (
    client_id VARCHAR(64) NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idem_key VARCHAR(128) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    response TEXT,
    sale_id UUID REFERENCES lab03_sales(id),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (client_id, operation, idem_key)
);
CREATE TABLE lab04_payments (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL UNIQUE REFERENCES lab03_sales(id),
    amount NUMERIC(22,2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(3) NOT NULL CHECK (currency='PEN'),
    status VARCHAR(16) NOT NULL CHECK (status='CAPTURED'),
    created_at TIMESTAMPTZ NOT NULL
);
