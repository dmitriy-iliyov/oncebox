-- liquibase formatted sql

-- changeset oncebox:outbox-2
SET @exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE table_schema = DATABASE()
    AND table_name = 'outbox_events'
    AND column_name = 'aggregate_key'
    );
SET @sql := IF(@exists = 0,
    'ALTER TABLE outbox_events ADD COLUMN aggregate_key VARCHAR(255) AFTER event_type',
    'SELECT 1'
    );
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
