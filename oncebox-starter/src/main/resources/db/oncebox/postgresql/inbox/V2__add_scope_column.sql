-- liquibase formatted sql

-- changeset oncebox:inbox-2
ALTER TABLE inbox_events ADD COLUMN IF NOT EXISTS scope VARCHAR(255) NOT NULL DEFAULT 'DEFAULT';

-- the key is found by its type: a table renamed by hand keeps the old name of its key
-- the body is a quoted literal and not $$: the DEV migrator splits a script at every semicolon outside quotes
DO '
DECLARE
    key_name TEXT;
    scoped BOOLEAN;
BEGIN
    SELECT c.conname, EXISTS (
        SELECT 1 FROM pg_attribute a
        WHERE a.attrelid = c.conrelid AND a.attnum = ANY (c.conkey) AND a.attname = ''scope''
    )
    INTO key_name, scoped
    FROM pg_constraint c
    WHERE c.conrelid = ''inbox_events''::regclass AND c.contype = ''p'';

    IF scoped THEN
        RETURN;
    END IF;
    IF key_name IS NOT NULL THEN
        EXECUTE format(''ALTER TABLE inbox_events DROP CONSTRAINT %I'', key_name);
    END IF;
    ALTER TABLE inbox_events ADD PRIMARY KEY (scope, id);
END
';

ALTER TABLE inbox_events ALTER COLUMN scope DROP DEFAULT;
