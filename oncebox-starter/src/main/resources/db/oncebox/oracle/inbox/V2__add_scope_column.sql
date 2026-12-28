-- liquibase formatted sql

-- changeset oncebox:inbox-2 endDelimiter:/
BEGIN
EXECUTE IMMEDIATE 'ALTER TABLE inbox_events ADD scope VARCHAR2(255 CHAR)';
EXCEPTION WHEN OTHERS THEN
    IF SQLCODE != -1430 THEN RAISE; END IF;
END;
/

BEGIN
EXECUTE IMMEDIATE 'UPDATE inbox_events SET scope = ''DEFAULT'' WHERE scope IS NULL';
EXECUTE IMMEDIATE 'ALTER TABLE inbox_events MODIFY (scope NOT NULL)';
EXCEPTION WHEN OTHERS THEN
    IF SQLCODE != -1442 THEN RAISE; END IF;
END;
/

DECLARE
    scoped NUMBER;
BEGIN
    SELECT COUNT(*) INTO scoped
    FROM user_constraints c
    JOIN user_cons_columns cc ON cc.constraint_name = c.constraint_name
    WHERE c.table_name = 'INBOX_EVENTS' AND c.constraint_type = 'P' AND cc.column_name = 'SCOPE';
    IF scoped = 0 THEN
        BEGIN
            EXECUTE IMMEDIATE 'ALTER TABLE inbox_events DROP PRIMARY KEY';
        EXCEPTION WHEN OTHERS THEN
            IF SQLCODE != -2441 THEN RAISE; END IF;
        END;
        EXECUTE IMMEDIATE 'ALTER TABLE inbox_events ADD PRIMARY KEY (scope, id)';
    END IF;
END;
/
