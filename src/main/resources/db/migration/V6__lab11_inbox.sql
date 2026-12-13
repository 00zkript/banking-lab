CREATE TABLE lab11_inbox (
    consumer_id VARCHAR(128) NOT NULL, event_id UUID NOT NULL, processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(consumer_id,event_id)
);
CREATE TABLE lab11_effects (
    consumer_id VARCHAR(128) NOT NULL, event_id UUID NOT NULL, aggregate_id UUID NOT NULL,
    event_type VARCHAR(64) NOT NULL, amount NUMERIC(22,2) NOT NULL CHECK(amount>=0), created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(consumer_id,event_id), FOREIGN KEY(consumer_id,event_id) REFERENCES lab11_inbox(consumer_id,event_id)
);
CREATE TABLE lab11_replays (
    id UUID PRIMARY KEY,event_id UUID NOT NULL,reason VARCHAR(256) NOT NULL,created_at TIMESTAMPTZ NOT NULL
);
