-- liquibase formatted sql

-- changeset oncebox:dlq-2
ALTER TABLE outbox_dlq_events ADD COLUMN IF NOT EXISTS aggregate_key VARCHAR(255);
