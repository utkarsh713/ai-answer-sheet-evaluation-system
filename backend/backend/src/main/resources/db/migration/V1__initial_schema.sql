-- V1: the full PROMOTE schema. Mirrors the schema created earlier by the Python Alembic migration, so an existing
-- database is baselined at V1 (see spring.flyway.baseline-on-migrate) instead of being recreated.
-- JSON-style columns are TEXT holding JSON strings (portable across MySQL and the H2 test database).
CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(255) NOT NULL, password_hash VARCHAR(255) NOT NULL, full_name VARCHAR(150) NOT NULL,
  role VARCHAR(20) NOT NULL, is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT uq_users_email UNIQUE (email));
CREATE INDEX ix_users_role ON users (role);
CREATE TABLE departments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(150) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT uq_departments_name UNIQUE (name));
CREATE TABLE programs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, department_id BIGINT NOT NULL, code VARCHAR(30) NOT NULL, name VARCHAR(150) NOT NULL, semesters INT NOT NULL DEFAULT 8,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_programs_department FOREIGN KEY (department_id) REFERENCES departments (id),
  CONSTRAINT uq_programs_dept_code UNIQUE (department_id, code));
CREATE TABLE subjects (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, program_id BIGINT NOT NULL, semester INT NOT NULL, code VARCHAR(30) NOT NULL, name VARCHAR(150) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_subjects_program FOREIGN KEY (program_id) REFERENCES programs (id),
  CONSTRAINT uq_subjects_program_code UNIQUE (program_id, code));
CREATE TABLE faculty_assignments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, subject_id BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_fa_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fa_subject FOREIGN KEY (subject_id) REFERENCES subjects (id),
  CONSTRAINT uq_fa_user_subject UNIQUE (user_id, subject_id));
CREATE TABLE student_profiles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, enrollment_no VARCHAR(50) NOT NULL, program_id BIGINT NOT NULL, semester INT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_sp_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_sp_program FOREIGN KEY (program_id) REFERENCES programs (id),
  CONSTRAINT uq_sp_user UNIQUE (user_id), CONSTRAINT uq_sp_enrollment UNIQUE (enrollment_no));
CREATE TABLE exams (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, title VARCHAR(200) NOT NULL, session VARCHAR(20) NOT NULL, subject_id BIGINT NOT NULL,
  exam_date DATE NOT NULL, max_marks DOUBLE NOT NULL, duration_minutes INT NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'draft',
  question_paper_path VARCHAR(500) NULL, created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_exams_subject FOREIGN KEY (subject_id) REFERENCES subjects (id),
  CONSTRAINT fk_exams_creator FOREIGN KEY (created_by) REFERENCES users (id));
CREATE INDEX ix_exam_subject_date ON exams (subject_id, exam_date);
CREATE INDEX ix_exams_status ON exams (status);
CREATE TABLE exam_questions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, exam_id BIGINT NOT NULL, number VARCHAR(20) NOT NULL, text TEXT NOT NULL, max_marks DOUBLE NOT NULL,
  answer_format VARCHAR(20) NOT NULL DEFAULT 'descriptive', negative_marks DOUBLE NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_eq_exam FOREIGN KEY (exam_id) REFERENCES exams (id) ON DELETE CASCADE,
  CONSTRAINT uq_eq_exam_number UNIQUE (exam_id, number));
CREATE TABLE answer_keys (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, question_id BIGINT NOT NULL, answer_text TEXT NOT NULL, variants TEXT NULL, concepts TEXT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_ak_question FOREIGN KEY (question_id) REFERENCES exam_questions (id) ON DELETE CASCADE,
  CONSTRAINT uq_ak_question UNIQUE (question_id));
CREATE TABLE marking_rubrics (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, question_id BIGINT NOT NULL, criteria TEXT NULL, partial_credit TEXT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_mr_question FOREIGN KEY (question_id) REFERENCES exam_questions (id) ON DELETE CASCADE,
  CONSTRAINT uq_mr_question UNIQUE (question_id));
CREATE TABLE answer_sheet_submissions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, exam_id BIGINT NOT NULL, student_id BIGINT NOT NULL, attempt INT NOT NULL DEFAULT 1,
  original_name VARCHAR(255) NOT NULL, stored_path VARCHAR(500) NOT NULL, sha256 VARCHAR(64) NOT NULL, mime VARCHAR(50) NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'uploaded', error TEXT NULL, uploaded_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_ass_exam FOREIGN KEY (exam_id) REFERENCES exams (id),
  CONSTRAINT fk_ass_student FOREIGN KEY (student_id) REFERENCES student_profiles (id),
  CONSTRAINT fk_ass_uploader FOREIGN KEY (uploaded_by) REFERENCES users (id),
  CONSTRAINT uq_ass_exam_student_attempt UNIQUE (exam_id, student_id, attempt));
CREATE INDEX ix_ass_sha256 ON answer_sheet_submissions (sha256);
CREATE INDEX ix_ass_status ON answer_sheet_submissions (status);
CREATE TABLE answer_sheet_pages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, submission_id BIGINT NOT NULL, page_no INT NOT NULL, image_path VARCHAR(500) NOT NULL, ocr_confidence DOUBLE NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_asp_submission FOREIGN KEY (submission_id) REFERENCES answer_sheet_submissions (id) ON DELETE CASCADE,
  CONSTRAINT uq_asp_submission_page UNIQUE (submission_id, page_no));
CREATE TABLE extracted_answers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, submission_id BIGINT NOT NULL, question_id BIGINT NOT NULL, text TEXT NULL, page_refs TEXT NULL,
  ocr_confidence DOUBLE NULL, mapping_confidence DOUBLE NULL, needs_review BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_ea_submission FOREIGN KEY (submission_id) REFERENCES answer_sheet_submissions (id) ON DELETE CASCADE,
  CONSTRAINT fk_ea_question FOREIGN KEY (question_id) REFERENCES exam_questions (id),
  CONSTRAINT uq_ea_submission_question UNIQUE (submission_id, question_id));
CREATE TABLE evaluation_jobs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, exam_id BIGINT NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'queued',
  total INT NOT NULL DEFAULT 0, completed INT NOT NULL DEFAULT 0, failed INT NOT NULL DEFAULT 0, created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_ej_exam FOREIGN KEY (exam_id) REFERENCES exams (id),
  CONSTRAINT fk_ej_creator FOREIGN KEY (created_by) REFERENCES users (id));
CREATE INDEX ix_ej_status ON evaluation_jobs (status);
CREATE TABLE question_evaluations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, job_id BIGINT NOT NULL, submission_id BIGINT NOT NULL, question_id BIGINT NOT NULL,
  suggested_marks DOUBLE NOT NULL, feedback TEXT NULL, rubric_matches TEXT NULL, eval_confidence DOUBLE NULL, model_meta TEXT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'pending_review',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_qe_job FOREIGN KEY (job_id) REFERENCES evaluation_jobs (id),
  CONSTRAINT fk_qe_submission FOREIGN KEY (submission_id) REFERENCES answer_sheet_submissions (id) ON DELETE CASCADE,
  CONSTRAINT fk_qe_question FOREIGN KEY (question_id) REFERENCES exam_questions (id),
  CONSTRAINT uq_qe_sub_q_job UNIQUE (submission_id, question_id, job_id));
CREATE INDEX ix_qe_status ON question_evaluations (status);
CREATE TABLE faculty_reviews (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, evaluation_id BIGINT NOT NULL, reviewer_id BIGINT NOT NULL, final_marks DOUBLE NOT NULL,
  comment TEXT NULL, reason TEXT NULL, decision VARCHAR(20) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_fr_eval FOREIGN KEY (evaluation_id) REFERENCES question_evaluations (id) ON DELETE CASCADE,
  CONSTRAINT fk_fr_reviewer FOREIGN KEY (reviewer_id) REFERENCES users (id));
CREATE TABLE published_results (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, submission_id BIGINT NOT NULL, version INT NOT NULL DEFAULT 1, total_marks DOUBLE NOT NULL, grade VARCHAR(5) NOT NULL,
  published_by BIGINT NOT NULL, published_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_pr_submission FOREIGN KEY (submission_id) REFERENCES answer_sheet_submissions (id),
  CONSTRAINT fk_pr_publisher FOREIGN KEY (published_by) REFERENCES users (id),
  CONSTRAINT uq_pr_submission_version UNIQUE (submission_id, version));
CREATE TABLE reevaluation_requests (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, result_id BIGINT NOT NULL, student_id BIGINT NOT NULL, reason TEXT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'open', resolution TEXT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_rr_result FOREIGN KEY (result_id) REFERENCES published_results (id),
  CONSTRAINT fk_rr_student FOREIGN KEY (student_id) REFERENCES student_profiles (id));
CREATE INDEX ix_rr_status ON reevaluation_requests (status);
CREATE TABLE notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, message VARCHAR(500) NOT NULL, is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_n_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE);
CREATE INDEX ix_n_user ON notifications (user_id);
CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NULL, action VARCHAR(80) NOT NULL, entity VARCHAR(50) NOT NULL, entity_id BIGINT NULL,
  detail TEXT NULL, created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));
CREATE INDEX ix_audit_user ON audit_logs (user_id);
CREATE INDEX ix_audit_action ON audit_logs (action);
