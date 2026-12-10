-- V2: columns the Java backend adds on top of the V1 schema. Safe for both fresh and baselined databases (additive only).
ALTER TABLE exams ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE answer_sheet_submissions ADD COLUMN size_bytes BIGINT NOT NULL DEFAULT 0;
ALTER TABLE answer_sheet_submissions ADD COLUMN page_count INT NULL;
