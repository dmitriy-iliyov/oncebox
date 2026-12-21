-- liquibase formatted sql

-- changeset oncebox:outbox-2
ALTER TABLE outbox_events ADD COLUMN IF NOT EXISTS aggregate_key VARCHAR(255);
