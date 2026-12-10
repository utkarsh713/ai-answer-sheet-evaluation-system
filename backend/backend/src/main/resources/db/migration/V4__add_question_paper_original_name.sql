-- V4: Persist the original question paper filename.
ALTER TABLE exams
ADD COLUMN question_paper_original_name VARCHAR(255) NULL;
