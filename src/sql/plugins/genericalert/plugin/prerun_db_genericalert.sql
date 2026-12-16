-- liquibase formatted sql
-- changeset genericalert:prerun-rename-rank-column dbms:mariadb,mysql
-- preconditions onFail:MARK_RAN onError:MARK_RAN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = database() AND table_name = 'workflow_appointment_reminder' AND column_name = 'rank'
-- comment: RANK is a reserved word of MySQL 8 and the backquoted name the DAO sent was refused by PostgreSQL and HSQLDB: the column is renamed alert_rank. A pre-execution script, so that it runs on every database whatever its installed version (a 4.1.0 beta does not replay an update script ending at 4.1.0).
ALTER TABLE workflow_appointment_reminder CHANGE `rank` alert_rank INT NOT NULL;

-- changeset genericalert:prerun-rename-rank-column-postgresql dbms:postgresql
-- preconditions onFail:MARK_RAN onError:MARK_RAN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'workflow_appointment_reminder' AND column_name = 'rank'
-- comment: PostgreSQL twin of the block above
ALTER TABLE workflow_appointment_reminder RENAME COLUMN rank TO alert_rank;

-- changeset genericalert:prerun-rename-rank-column-hsqldb dbms:hsqldb
-- preconditions onFail:MARK_RAN onError:MARK_RAN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'WORKFLOW_APPOINTMENT_REMINDER' AND column_name = 'RANK'
-- comment: HSQLDB twin of the block above
ALTER TABLE workflow_appointment_reminder ALTER COLUMN rank RENAME TO alert_rank;
