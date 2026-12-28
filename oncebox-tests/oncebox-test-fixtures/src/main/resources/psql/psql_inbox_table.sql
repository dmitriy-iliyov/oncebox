CREATE TABLE IF NOT EXISTS inbox_events(
    scope VARCHAR(255) NOT NULL,
    id UUID NOT NULL,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (scope, id)
);

CREATE INDEX IF NOT EXISTS idx_inbox_by_consumed_at ON inbox_events(consumed_at);