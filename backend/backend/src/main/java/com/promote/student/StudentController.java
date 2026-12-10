package com.promote.student;

import com.promote.common.ApiException;
import com.promote.security.AuthUser;
import com.promote.upload.UploadService;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/student")
@PreAuthorize("hasRole('STUDENT')")
public class StudentController {

    public record Profile(Long id, String fullName, String email,
            String enrollmentNo, String program, String programCode,
            String department, int semester) {}

    public record ResultItem(Long submissionId, Long examId,
            String examTitle, String subject, LocalDate examDate,
            Double maxMarks, String submissionStatus, Long resultId,
            Integer version, Double totalMarks, String grade,
            LocalDateTime publishedAt) {}

    public record ReevaluationRequest(
            @NotBlank @Size(min = 10, max = 2000) String reason) {}

    public record ReevaluationOut(Long requestId, Long resultId, String status) {}

    public record ExamItem(Long id, String title, String session,
            String subject, LocalDate examDate, Double maxMarks,
            Integer durationMinutes, String submissionStatus,
            LocalDateTime submittedAt) {}

    private final NamedParameterJdbcTemplate jdbc;
    private final UploadService uploads;

    public StudentController(NamedParameterJdbcTemplate jdbc, UploadService uploads) {
        this.jdbc = jdbc;
        this.uploads = uploads;
    }

    private Long studentProfileId(Long userId) {
        var params = new MapSqlParameterSource("userId", userId);
        return jdbc.query(
                "SELECT id FROM student_profiles WHERE user_id = :userId",
                params,
                rs -> {
                    if (!rs.next()) throw ApiException.notFound("Student profile");
                    return rs.getLong("id");
                });
    }

    @GetMapping("/exams")
    public List<ExamItem> exams(@AuthenticationPrincipal AuthUser me) {
        Long profileId = studentProfileId(me.id());

        var params = new MapSqlParameterSource("studentId", profileId);

        return jdbc.query(
                """
                SELECT e.id, e.title, e.session, sub.name AS subject_name,
                       e.exam_date, e.max_marks, e.duration_minutes,
                       s.status AS submission_status, s.created_at AS submitted_at
                FROM student_profiles sp
                JOIN exams e ON e.status = 'scheduled'
                JOIN subjects sub ON sub.id = e.subject_id
                    AND sub.program_id = sp.program_id
                    AND sub.semester = sp.semester
                LEFT JOIN answer_sheet_submissions s
                    ON s.exam_id = e.id AND s.student_id = sp.id
                WHERE sp.id = :studentId
                ORDER BY e.exam_date ASC, e.id ASC
                """,
                params,
                (rs, row) -> new ExamItem(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getString("session"),
                        rs.getString("subject_name"),
                        rs.getDate("exam_date") == null ? null : rs.getDate("exam_date").toLocalDate(),
                        rs.getDouble("max_marks"),
                        rs.getInt("duration_minutes"),
                        rs.getString("submission_status"),
                        rs.getTimestamp("submitted_at") == null ? null :
                                rs.getTimestamp("submitted_at").toLocalDateTime()
                ));
    }

    @PostMapping(value = "/exams/{examId}/submission",
            consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public void uploadExamSubmission(
            @PathVariable Long examId,
            @RequestPart("file") MultipartFile file) {
        throw ApiException.forbidden(
                "Physical examination answer sheets must be uploaded by authorized university examination staff."
        );
    }
    @GetMapping("/profile")
    public Profile profile(@AuthenticationPrincipal AuthUser me) {
        var params = new MapSqlParameterSource("userId", me.id());
        return jdbc.query(
                """
                SELECT u.id, u.full_name, u.email, sp.enrollment_no, sp.semester,
                       p.name AS program_name, p.code AS program_code,
                       d.name AS department_name
                FROM users u
                JOIN student_profiles sp ON sp.user_id = u.id
                JOIN programs p ON p.id = sp.program_id
                JOIN departments d ON d.id = p.department_id
                WHERE u.id = :userId
                """,
                params,
                rs -> {
                    if (!rs.next()) throw ApiException.notFound("Student profile");
                    return new Profile(rs.getLong("id"), rs.getString("full_name"),
                            rs.getString("email"), rs.getString("enrollment_no"),
                            rs.getString("program_name"), rs.getString("program_code"),
                            rs.getString("department_name"), rs.getInt("semester"));
                });
    }

    @GetMapping("/results")
    public List<ResultItem> results(@AuthenticationPrincipal AuthUser me) {
        Long profileId = studentProfileId(me.id());
        var params = new MapSqlParameterSource("studentId", profileId);

        return jdbc.query(
                """
                SELECT s.id AS submission_id, e.id AS exam_id,
                       e.title AS exam_title, sub.name AS subject_name,
                       e.exam_date, e.max_marks, s.status AS submission_status,
                       pr.id AS result_id, pr.version, pr.total_marks,
                       pr.grade, pr.published_at
                FROM answer_sheet_submissions s
                JOIN exams e ON e.id = s.exam_id
                JOIN subjects sub ON sub.id = e.subject_id
                LEFT JOIN published_results pr ON pr.id = (
                    SELECT pr2.id FROM published_results pr2
                    WHERE pr2.submission_id = s.id
                    ORDER BY pr2.version DESC LIMIT 1
                )
                WHERE s.student_id = :studentId
                ORDER BY e.exam_date DESC, s.id DESC
                """,
                params,
                (rs, row) -> new ResultItem(
                        rs.getLong("submission_id"), rs.getLong("exam_id"),
                        rs.getString("exam_title"), rs.getString("subject_name"),
                        rs.getDate("exam_date").toLocalDate(),
                        rs.getDouble("max_marks"), rs.getString("submission_status"),
                        rs.getObject("result_id") == null ? null : rs.getLong("result_id"),
                        rs.getObject("version") == null ? null : rs.getInt("version"),
                        rs.getObject("total_marks") == null ? null : rs.getDouble("total_marks"),
                        rs.getString("grade"),
                        rs.getTimestamp("published_at") == null ? null :
                                rs.getTimestamp("published_at").toLocalDateTime()));
    }

    @PostMapping("/results/{resultId}/reevaluation")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ReevaluationOut requestReevaluation(
            @PathVariable Long resultId,
            @Valid @RequestBody ReevaluationRequest body,
            @AuthenticationPrincipal AuthUser me) {

        Long profileId = studentProfileId(me.id());
        var params = new MapSqlParameterSource()
                .addValue("resultId", resultId)
                .addValue("studentId", profileId);

        Integer owned = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM published_results pr
                JOIN answer_sheet_submissions s ON s.id = pr.submission_id
                WHERE pr.id = :resultId AND s.student_id = :studentId
                """, params, Integer.class);

        if (owned == null || owned == 0) {
            throw ApiException.notFound("Published result");
        }

        Integer existing = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM reevaluation_requests
                WHERE result_id = :resultId AND student_id = :studentId
                  AND status = 'open'
                """, params, Integer.class);

        if (existing != null && existing > 0) {
            throw ApiException.conflict("An open re-evaluation request already exists");
        }

        var insertParams = new MapSqlParameterSource()
                .addValue("resultId", resultId)
                .addValue("studentId", profileId)
                .addValue("reason", body.reason().trim());

        var keyHolder = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(
                """
                INSERT INTO reevaluation_requests
                    (result_id, student_id, reason, status)
                VALUES (:resultId, :studentId, :reason, 'open')
                """,
                insertParams, keyHolder, new String[]{"id"});

        Number requestId = keyHolder.getKey();
        return new ReevaluationOut(
                requestId == null ? null : requestId.longValue(), resultId, "open");
    }
}
