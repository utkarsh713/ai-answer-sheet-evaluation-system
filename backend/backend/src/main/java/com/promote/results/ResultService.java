package com.promote.results;

import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.domain.AnswerSheetSubmission;
import com.promote.domain.Exam;
import com.promote.domain.PublishedResult;
import com.promote.exam.ExamService;
import com.promote.repo.PublishedResultRepository;
import com.promote.repo.SubmissionRepository;
import com.promote.security.AuthUser;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResultService {

    public record PublishOut(
        Long resultId,
        Long submissionId,
        int version,
        double totalMarks,
        double maxMarks,
        double percentage,
        LocalDateTime publishedAt
    ) {}

    private final JdbcTemplate jdbc;
    private final ExamService exams;
    private final SubmissionRepository submissions;
    private final PublishedResultRepository results;
    private final AuditService audit;

    public ResultService(
            JdbcTemplate jdbc,
            ExamService exams,
            SubmissionRepository submissions,
            PublishedResultRepository results,
            AuditService audit) {
        this.jdbc = jdbc;
        this.exams = exams;
        this.submissions = submissions;
        this.results = results;
        this.audit = audit;
    }

    @Transactional
    public PublishOut publish(Long submissionId, AuthUser user) {
        AnswerSheetSubmission submission = submissions.findById(submissionId)
            .orElseThrow(() -> ApiException.notFound("Submission"));

        Exam exam = exams.getAccessible(submission.getExamId(), user);

        Long latestJobId = jdbc.queryForObject(
            "SELECT MAX(job_id) FROM question_evaluations WHERE submission_id = ?",
            Long.class,
            submissionId
        );

        if (latestJobId == null) {
            throw ApiException.conflict("This submission has no AI evaluation yet");
        }

        Long configuredQuestions = jdbc.queryForObject(
            "SELECT COUNT(*) FROM exam_questions WHERE exam_id = ?",
            Long.class,
            exam.getId()
        );

        Long evaluatedQuestions = jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM question_evaluations qe
            JOIN exam_questions q
              ON q.id = qe.question_id AND q.exam_id = ?
            WHERE qe.submission_id = ? AND qe.job_id = ?
            """,
            Long.class,
            exam.getId(),
            submissionId,
            latestJobId
        );

        if (configuredQuestions == null || configuredQuestions == 0
                || !configuredQuestions.equals(evaluatedQuestions)) {
            throw ApiException.conflict(
                "Every configured exam question must have an evaluation before publishing"
            );
        }

        Long pendingQuestions = jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM question_evaluations
            WHERE submission_id = ? AND job_id = ?
              AND status NOT IN ('approved', 'adjusted')
            """,
            Long.class,
            submissionId,
            latestJobId
        );

        if (pendingQuestions != null && pendingQuestions > 0) {
            throw ApiException.conflict(
                "Faculty review must be completed for every question before publishing"
            );
        }

        Long reviewedQuestions = jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM question_evaluations qe
            JOIN faculty_reviews fr ON fr.id = (
                SELECT MAX(fr2.id)
                FROM faculty_reviews fr2
                WHERE fr2.evaluation_id = qe.id
            )
            WHERE qe.submission_id = ? AND qe.job_id = ?
            """,
            Long.class,
            submissionId,
            latestJobId
        );

        if (reviewedQuestions == null || !reviewedQuestions.equals(configuredQuestions)) {
            throw ApiException.conflict(
                "A latest faculty review is required for every evaluated question"
            );
        }

        Double totalMarks = jdbc.queryForObject(
            """
            SELECT COALESCE(SUM(fr.final_marks), 0)
            FROM question_evaluations qe
            JOIN faculty_reviews fr ON fr.id = (
                SELECT MAX(fr2.id)
                FROM faculty_reviews fr2
                WHERE fr2.evaluation_id = qe.id
            )
            WHERE qe.submission_id = ? AND qe.job_id = ?
            """,
            Double.class,
            submissionId,
            latestJobId
        );

        double obtained = totalMarks == null ? 0d : totalMarks;
        double maximum = exam.getMaxMarks();

        if (!Double.isFinite(obtained) || obtained < 0 || obtained > maximum + 1e-9) {
            throw ApiException.conflict(
                "Reviewed marks exceed the examination maximum or are invalid"
            );
        }

        LocalDateTime latestReviewAt = jdbc.queryForObject(
            """
            SELECT MAX(fr.created_at)
            FROM question_evaluations qe
            JOIN faculty_reviews fr ON fr.id = (
                SELECT MAX(fr2.id)
                FROM faculty_reviews fr2
                WHERE fr2.evaluation_id = qe.id
            )
            WHERE qe.submission_id = ? AND qe.job_id = ?
            """,
            LocalDateTime.class,
            submissionId,
            latestJobId
        );

        PublishedResult previous = results
            .findFirstBySubmissionIdOrderByVersionDesc(submissionId)
            .orElse(null);

        if (previous != null && latestReviewAt != null
                && previous.getPublishedAt() != null
                && !latestReviewAt.isAfter(previous.getPublishedAt())) {
            throw ApiException.conflict(
                "Results are already published. Complete a new faculty review before publishing another version"
            );
        }

        int version = previous == null ? 1 : previous.getVersion() + 1;

        PublishedResult result = new PublishedResult();
        result.setSubmissionId(submissionId);
        result.setVersion(version);
        result.setTotalMarks(obtained);
        result.setGrade(null);
        result.setPublishedBy(user.id());
        result.setPublishedAt(LocalDateTime.now());

        results.saveAndFlush(result);

        double percentage = Math.round((obtained / maximum) * 10000.0) / 100.0;

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("exam_id", exam.getId());
        detail.put("submission_id", submissionId);
        detail.put("version", version);
        detail.put("total_marks", obtained);
        detail.put("max_marks", maximum);
        detail.put("percentage", percentage);

        audit.log(
            user.id(),
            "result.publish",
            "published_result",
            result.getId(),
            detail
        );

        String notificationMessage =
            "Your result for " + exam.getTitle()
            + " has been published. Final marks: "
            + obtained + " / " + maximum
            + " (" + percentage + "%).";

        int notificationRows = jdbc.update(
            """
            INSERT INTO notifications
                (user_id, message, is_read, created_at, updated_at)
            SELECT
                sp.user_id, ?, FALSE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
            FROM answer_sheet_submissions s
            JOIN student_profiles sp ON sp.id = s.student_id
            WHERE s.id = ?
            """,
            notificationMessage,
            submissionId
        );

        if (notificationRows != 1) {
            throw ApiException.conflict(
                "Could not create the student's result notification"
            );
        }

        return new PublishOut(
            result.getId(),
            submissionId,
            version,
            obtained,
            maximum,
            percentage,
            result.getPublishedAt()
        );
    }

    public record ResultRow(
        Long submissionId,
        Long resultId,
        Long examId,
        String examTitle,
        String enrollmentNo,
        String studentName,
        String department,
        String subject,
        Double marks,
        Double maxMarks,
        Double percentage,
        String status,
        LocalDateTime publishedAt
    ) {}

    @Transactional(readOnly = true)
    public java.util.List<ResultRow> list(AuthUser user) {
        String accessFilter = "";
        java.util.List<Object> params = new java.util.ArrayList<>();

        if (user.isFaculty()) {
            java.util.List<Long> subjectIds = jdbc.queryForList(
                "SELECT subject_id FROM faculty_assignments WHERE user_id = ?",
                Long.class,
                user.id()
            );

            if (subjectIds.isEmpty()) {
                return java.util.List.of();
            }

            accessFilter = " AND e.subject_id IN (" +
                String.join(",", java.util.Collections.nCopies(subjectIds.size(), "?")) + ")";
            params.addAll(subjectIds);
        }

        String sql = """
            SELECT
                s.id AS submission_id,
                pr.id AS result_id,
                e.id AS exam_id,
                e.title AS exam_title,
                sp.enrollment_no AS enrollment_no,
                u.full_name AS student_name,
                d.name AS department,
                sub.name AS subject,
                pr.total_marks AS marks,
                e.max_marks AS max_marks,
                ROUND((pr.total_marks / e.max_marks) * 100, 2) AS percentage,
                CASE
                    WHEN pr.id IS NOT NULL THEN 'published'
                    ELSE s.status
                END AS status,
                pr.published_at AS published_at
            FROM answer_sheet_submissions s
            JOIN exams e ON e.id = s.exam_id
            JOIN subjects sub ON sub.id = e.subject_id
            JOIN student_profiles sp ON sp.id = s.student_id
            JOIN users u ON u.id = sp.user_id
            JOIN programs p ON p.id = sp.program_id
            JOIN departments d ON d.id = p.department_id
            LEFT JOIN published_results pr ON pr.id = (
                SELECT pr2.id
                FROM published_results pr2
                WHERE pr2.submission_id = s.id
                ORDER BY pr2.version DESC
                LIMIT 1
            )
            WHERE 1 = 1
            """ + accessFilter + """
            ORDER BY s.created_at DESC, s.id DESC
            """;

        return jdbc.query(sql, (rs, rowNum) -> {
            java.sql.Timestamp timestamp = rs.getTimestamp("published_at");

            return new ResultRow(
                rs.getLong("submission_id"),
                rs.getObject("result_id", Long.class),
                rs.getLong("exam_id"),
                rs.getString("exam_title"),
                rs.getString("enrollment_no"),
                rs.getString("student_name"),
                rs.getString("department"),
                rs.getString("subject"),
                (Double) rs.getObject("marks"),
                rs.getDouble("max_marks"),
                (Double) rs.getObject("percentage"),
                rs.getString("status"),
                timestamp == null ? null : timestamp.toLocalDateTime()
            );
        }, params.toArray());
    }
}