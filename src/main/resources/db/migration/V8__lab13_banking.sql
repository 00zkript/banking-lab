CREATE TABLE lab13_accounts (
    id UUID PRIMARY KEY, owner VARCHAR(100) NOT NULL,
    currency VARCHAR(3) NOT NULL CHECK(currency='PEN'),
    balance NUMERIC(22,2) NOT NULL CHECK(balance>=0), created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE lab13_operations (
    id UUID PRIMARY KEY, kind VARCHAR(16) NOT NULL CHECK(kind IN ('DEPOSIT','WITHDRAWAL','TRANSFER')),
    source_id UUID REFERENCES lab13_accounts(id), target_id UUID REFERENCES lab13_accounts(id),
    amount NUMERIC(14,2) NOT NULL CHECK(amount>0), currency VARCHAR(3) NOT NULL CHECK(currency='PEN'),
    created_at TIMESTAMPTZ NOT NULL,
    CHECK((kind='DEPOSIT' AND source_id IS NULL AND target_id IS NOT NULL)
       OR (kind='WITHDRAWAL' AND source_id IS NOT NULL AND target_id IS NULL)
       OR (kind='TRANSFER' AND source_id IS NOT NULL AND target_id IS NOT NULL AND source_id<>target_id))
);
CREATE TABLE lab13_movements (
    operation_id UUID NOT NULL REFERENCES lab13_operations(id), account_id UUID NOT NULL REFERENCES lab13_accounts(id),
    delta NUMERIC(14,2) NOT NULL CHECK(delta<>0), balance_after NUMERIC(22,2) NOT NULL CHECK(balance_after>=0),
    created_at TIMESTAMPTZ NOT NULL, PRIMARY KEY(operation_id,account_id)
);
CREATE INDEX lab13_movements_history ON lab13_movements(account_id,created_at,operation_id);
CREATE TABLE lab13_claims (
    client_id VARCHAR(64) NOT NULL, operation VARCHAR(16) NOT NULL, idem_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL, response TEXT, created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(client_id,operation,idem_key)
);
CREATE TABLE lab13_outbox (
    id UUID PRIMARY KEY, aggregate_id UUID NOT NULL REFERENCES lab13_operations(id), payload TEXT NOT NULL,
    state VARCHAR(16) NOT NULL CHECK(state IN ('PENDING','IN_FLIGHT','SENT')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK(attempts>=0), available_at TIMESTAMPTZ NOT NULL,
    lease_token UUID, lease_until TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL, sent_at TIMESTAMPTZ, last_error VARCHAR(64),
    CHECK((state='IN_FLIGHT' AND lease_token IS NOT NULL AND lease_until IS NOT NULL)
       OR (state<>'IN_FLIGHT' AND lease_token IS NULL AND lease_until IS NULL)),
    CHECK((state='SENT')=(sent_at IS NOT NULL))
);
CREATE INDEX lab13_outbox_work ON lab13_outbox(available_at,created_at) WHERE state<>'SENT';
CREATE TABLE lab13_inbox (
    consumer_id VARCHAR(128) NOT NULL, event_id UUID NOT NULL, processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(consumer_id,event_id)
);
CREATE TABLE lab13_notifications (
    event_id UUID PRIMARY KEY, consumer_id VARCHAR(128) NOT NULL, operation_id UUID NOT NULL,
    state VARCHAR(16) NOT NULL CHECK(state IN ('PENDING','IN_FLIGHT','DELIVERED')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK(attempts>=0), available_at TIMESTAMPTZ NOT NULL,
    lease_token UUID, lease_until TIMESTAMPTZ, last_error VARCHAR(64), delivered_at TIMESTAMPTZ,
    FOREIGN KEY(consumer_id,event_id) REFERENCES lab13_inbox(consumer_id,event_id),
    CHECK((state='IN_FLIGHT' AND lease_token IS NOT NULL AND lease_until IS NOT NULL)
       OR (state<>'IN_FLIGHT' AND lease_token IS NULL AND lease_until IS NULL)),
    CHECK((state='DELIVERED')=(delivered_at IS NOT NULL))
);
CREATE INDEX lab13_notifications_work ON lab13_notifications(available_at) WHERE state<>'DELIVERED';
-- Independent simulated provider: its idempotency key is event_id, not the local SQL transaction.
CREATE TABLE lab13_provider_receipts (event_id UUID PRIMARY KEY, delivered_at TIMESTAMPTZ NOT NULL);
