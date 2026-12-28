-- liquibase formatted sql

-- changeset oncebox:inbox-2
SET @exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE table_schema = DATABASE()
    AND table_name = 'inbox_events'
    AND column_name = 'scope'
);
SET @sql := IF(@exists = 0,
    'ALTER TABLE inbox_events
        ADD COLUMN scope VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT ''DEFAULT'' FIRST,
        DROP PRIMARY KEY,
        ADD PRIMARY KEY (scope, id)',
    'SELECT 1'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE inbox_events ALTER COLUMN scope DROP DEFAULT;
