package com.promote.review;

import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.domain.AnswerSheetSubmission;
import com.promote.domain.Exam;
import com.promote.domain.FacultyReview;
import com.promote.domain.QuestionEvaluation;
import com.promote.exam.ExamService;
import com.promote.repo.FacultyAssignmentRepository;
import com.promote.repo.FacultyReviewRepository;
import com.promote.repo.QuestionEvaluationRepository;
import com.promote.repo.SubmissionRepository;
import com.promote.security.AuthUser;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    public record ReviewItem(
        Long evaluationId,
        Long submissionId,
        Long examId,
        String examTitle,
        String enrollmentNo,
        String studentName,
        String questionNumber,
        String questionText,
        double suggestedMarks,
        double maxMarks,
        Double confidence,
        String feedback,
        String rubricMatches
    ) {}

    public record ReviewOut(
        Long evaluationId,
        Long submissionId,
        String status,
        double finalMarks,
        String decision
    ) {}

    public record ReviewIn(
        Double finalMarks,
        String comment,
        String reason,
        String decision
    ) {}

    private final JdbcTemplate jdbc;
    private final ExamService exams;
    private final FacultyAssignmentRepository assignments;
    private final QuestionEvaluationRepository evaluations;
    private final FacultyReviewRepository reviews;
    private final SubmissionRepository submissions;
    private final AuditService audit;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper;

    public ReviewService(
            JdbcTemplate jdbc,
            ExamService exams,
            FacultyAssignmentRepository assignments,
            QuestionEvaluationRepository evaluations,
            FacultyReviewRepository reviews,
            SubmissionRepository submissions,
            AuditService audit,
            com.fasterxml.jackson.databind.ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.exams = exams;
        this.assignments = assignments;
        this.evaluations = evaluations;
        this.reviews = reviews;
        this.submissions = submissions;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ReviewItem> queue(AuthUser user) {
        String sql = """
            SELECT
                qe.id AS evaluation_id,
                qe.submission_id,
                s.exam_id,
                e.title AS exam_title,
                sp.enrollment_no,
                u.full_name AS student_name,
                q.number AS question_number,
                q.text AS question_text,
                qe.suggested_marks,
                q.max_marks,
                qe.eval_confidence AS confidence,
                qe.feedback,
                qe.rubric_matches
            FROM question_evaluations qe
            JOIN answer_sheet_submissions s ON s.id = qe.submission_id
            JOIN exams e ON e.id = s.exam_id
            JOIN exam_questions q ON q.id = qe.question_id AND q.exam_id = s.exam_id
            JOIN student_profiles sp ON sp.id = s.student_id
            JOIN users u ON u.id = sp.user_id
            WHERE qe.status = 'pending_review'
              AND e.status <> 'archived'
              AND qe.job_id = (
                  SELECT MAX(qe2.job_id)
                  FROM question_evaluations qe2
                  WHERE qe2.submission_id = s.id
              )
            """;

        List<Object> args = new ArrayList<>();

        if (user.isFaculty()) {
            List<Long> subjectIds = assignments.subjectIdsOf(user.id());
            if (subjectIds.isEmpty()) return List.of();

            String placeholders = String.join(
                ",", Collections.nCopies(subjectIds.size(), "?")
            );
            sql += " AND e.subject_id IN (" + placeholders + ")";
            args.addAll(subjectIds);
        }

        sql += " ORDER BY qe.created_at ASC, qe.id ASC";

        return jdbc.query(sql, (rs, rowNum) -> mapItem(rs), args.toArray());
    }

    private ReviewItem mapItem(ResultSet rs) throws SQLException {
        double confidenceValue = rs.getDouble("confidence");
        Double confidence = rs.wasNull() ? null : confidenceValue;

        return new ReviewItem(
            rs.getLong("evaluation_id"),
            rs.getLong("submission_id"),
            rs.getLong("exam_id"),
            rs.getString("exam_title"),
            rs.getString("enrollment_no"),
            rs.getString("student_name"),
            rs.getString("question_number"),
            rs.getString("question_text"),
            rs.getDouble("suggested_marks"),
            rs.getDouble("max_marks"),
            confidence,
            rs.getString("feedback"),
            rs.getString("rubric_matches")
        );
    }


    @Transactional(readOnly = true)
    public Map<String, Object> submissionDetail(Long submissionId, AuthUser user) {
        Map<String, Object> submission;
        try {
            submission = jdbc.queryForMap("""
                SELECT
                    s.id AS submission_id,
                    s.exam_id,
                    s.original_name,
                    s.status AS submission_status,
                    s.page_count,
                    s.created_at AS submitted_at,
                    e.title AS exam_title,
                    sp.enrollment_no,
                    u.full_name AS student_name
                FROM answer_sheet_submissions s
                JOIN exams e ON e.id = s.exam_id
                JOIN student_profiles sp ON sp.id = s.student_id
                JOIN users u ON u.id = sp.user_id
                WHERE s.id = ?
                """, submissionId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw ApiException.notFound("Submission");
        }

        Long examId = ((Number) submission.get("exam_id")).longValue();
        exams.getAccessible(examId, user);

        Long latestJobId = jdbc.query(
            "SELECT MAX(job_id) FROM question_evaluations WHERE submission_id = ?",
            rs -> {
                if (!rs.next()) return null;
                long value = rs.getLong(1);
                return rs.wasNull() ? null : value;
            },
            submissionId
        );

        List<Map<String, Object>> questionDetails = new ArrayList<>();

        if (latestJobId != null) {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT
                    qe.id AS evaluation_id,
                    qe.question_id,
                    qe.suggested_marks,
                    qe.feedback AS evaluation_feedback,
                    qe.rubric_matches,
                    qe.eval_confidence,
                    qe.model_meta,
                    qe.status AS evaluation_status,
                    q.number AS question_number,
                    q.text AS question_text,
                    q.max_marks,
                    ak.answer_text AS expected_answer,
                    ak.variants AS answer_variants,
                    ak.concepts AS expected_concepts,
                    fr.final_marks,
                    fr.decision AS review_decision,
                    fr.comment AS review_comment,
                    fr.reason AS review_reason
                FROM question_evaluations qe
                JOIN exam_questions q
                    ON q.id = qe.question_id AND q.exam_id = ?
                LEFT JOIN answer_keys ak ON ak.question_id = q.id
                LEFT JOIN faculty_reviews fr ON fr.id = (
                    SELECT MAX(fr2.id)
                    FROM faculty_reviews fr2
                    WHERE fr2.evaluation_id = qe.id
                )
                WHERE qe.submission_id = ? AND qe.job_id = ?
                ORDER BY q.id ASC
                """, examId, submissionId, latestJobId);

            for (Map<String, Object> row : rows) {
                Map<String, Object> question = new LinkedHashMap<>();
                Map<String, Object> meta = jsonObject(row.get("model_meta"));

                question.put("evaluationId", row.get("evaluation_id"));
                question.put("questionId", row.get("question_id"));
                question.put("questionNumber", row.get("question_number"));
                question.put("questionText", row.get("question_text"));
                question.put("maxMarks", row.get("max_marks"));
                question.put("suggestedMarks", row.get("suggested_marks"));
                question.put("finalMarks", row.get("final_marks"));
                question.put("marks", row.get("final_marks") != null
                    ? row.get("final_marks") : row.get("suggested_marks"));
                question.put("confidence", row.get("eval_confidence"));
                question.put("status", row.get("evaluation_status"));
                question.put("feedback", row.get("evaluation_feedback"));
                question.put("rubricMatches", jsonValue(row.get("rubric_matches")));
                question.put("expectedAnswer", row.get("expected_answer"));
                question.put("answerVariants", jsonValue(row.get("answer_variants")));
                question.put("expectedConcepts", jsonValue(row.get("expected_concepts")));
                question.put("reviewDecision", row.get("review_decision"));
                question.put("reviewComment", row.get("review_comment"));
                question.put("reviewReason", row.get("review_reason"));

                question.put("strengths", meta.getOrDefault("strengths", List.of()));
                question.put("improvements", meta.getOrDefault("improvements", List.of()));
                question.put("reviewRequired", meta.get("review_required"));
                question.put("reviewReasons", meta.getOrDefault("review_reasons", List.of()));
                question.put("studentAnswers",
                    meta.getOrDefault("subpart_evaluations", List.of()));

                questionDetails.add(question);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("submissionId", submission.get("submission_id"));
        result.put("examId", examId);
        result.put("examTitle", submission.get("exam_title"));
        result.put("studentName", submission.get("student_name"));
        result.put("enrollmentNo", submission.get("enrollment_no"));
        result.put("originalName", submission.get("original_name"));
        result.put("status", submission.get("submission_status"));
        result.put("pageCount", submission.get("page_count"));
        result.put("submittedAt", submission.get("submitted_at"));
        result.put("latestJobId", latestJobId);
        result.put("questions", questionDetails);
        return result;
    }

    private Map<String, Object> jsonObject(Object value) {
        if (value == null) return Map.of();
        try {
            Object parsed = mapper.readValue(value.toString(), Object.class);
            if (parsed instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();
                map.forEach((key, item) -> result.put(String.valueOf(key), item));
                return result;
            }
        } catch (Exception ignored) {
            // Keep the detail response usable if legacy JSON is malformed.
        }
        return Map.of();
    }

    private Object jsonValue(Object value) {
        if (value == null) return List.of();
        try {
            return mapper.readValue(value.toString(), Object.class);
        } catch (Exception ignored) {
            return value;
        }
    }

    @Transactional
    public ReviewOut submit(Long evaluationId, ReviewIn in, AuthUser user) {
        if (in == null || in.finalMarks() == null) {
            throw ApiException.unprocessable("final_marks is required");
        }

        if (!Double.isFinite(in.finalMarks())) {
            throw ApiException.unprocessable("final_marks must be a finite number");
        }

        if (in.decision() == null ||
                !(in.decision().equalsIgnoreCase("approve")
                || in.decision().equalsIgnoreCase("adjust"))) {
            throw ApiException.unprocessable("decision must be approve or adjust");
        }

        QuestionEvaluation evaluation = evaluations.findById(evaluationId)
            .orElseThrow(() -> ApiException.notFound("Question evaluation"));

        if (!"pending_review".equals(evaluation.getStatus())) {
            throw ApiException.conflict("This question has already been reviewed");
        }

        AnswerSheetSubmission submission = submissions.findById(evaluation.getSubmissionId())
            .orElseThrow(() -> ApiException.notFound("Submission"));

        Exam exam = exams.getAccessible(submission.getExamId(), user);

        Double maxMarks = jdbc.query(
            "SELECT max_marks FROM exam_questions WHERE id=? AND exam_id=?",
            rs -> rs.next() ? rs.getDouble(1) : null,
            evaluation.getQuestionId(),
            exam.getId()
        );

        if (maxMarks == null) {
            throw ApiException.notFound("Exam question");
        }

        double finalMarks = in.finalMarks();

        if (finalMarks < 0 || finalMarks > maxMarks) {
            throw ApiException.unprocessable(
                "final_marks must be between 0 and " + maxMarks
            );
        }

        Long latestJobId = jdbc.query(
            "SELECT MAX(job_id) FROM question_evaluations WHERE submission_id=?",
            rs -> rs.next() ? rs.getLong(1) : null,
            submission.getId()
        );

        if (latestJobId == null || !latestJobId.equals(evaluation.getJobId())) {
            throw ApiException.conflict("This evaluation is no longer the latest evaluation");
        }

        String decision = in.decision().equalsIgnoreCase("approve")
            ? "approved" : "adjusted";

        FacultyReview review = new FacultyReview();
        review.setEvaluationId(evaluation.getId());
        review.setReviewerId(user.id());
        review.setFinalMarks(finalMarks);
        review.setComment(in.comment());
        review.setReason(in.reason());
        review.setDecision(decision);
        reviews.saveAndFlush(review);

        evaluation.setStatus(decision);
        evaluations.saveAndFlush(evaluation);

        Long pending = jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM question_evaluations
            WHERE submission_id=? AND job_id=? AND status='pending_review'
            """,
            Long.class,
            submission.getId(),
            latestJobId
        );

        if (pending != null && pending == 0) {
            submission.setStatus("reviewed");
            submissions.saveAndFlush(submission);
        }

        audit.log(
            user.id(),
            "evaluation." + decision,
            "question_evaluation",
            evaluation.getId(),
            Map.of(
                "submission_id", submission.getId(),
                "exam_id", exam.getId(),
                "final_marks", finalMarks,
                "decision", decision
            )
        );

        return new ReviewOut(
            evaluation.getId(),
            submission.getId(),
            decision,
            finalMarks,
            decision
        );
    }
}
