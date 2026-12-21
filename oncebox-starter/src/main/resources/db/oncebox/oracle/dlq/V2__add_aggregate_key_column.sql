-- liquibase formatted sql

-- changeset oncebox:dlq-2 endDelimiter:/
BEGIN
EXECUTE IMMEDIATE 'ALTER TABLE outbox_dlq_events ADD aggregate_key VARCHAR2(255 CHAR)';
EXCEPTION WHEN OTHERS THEN
    IF SQLCODE != -1430 THEN RAISE; END IF;
END;
/
