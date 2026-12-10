package com.promote.dashboard;

import com.promote.repo.ExamRepository;
import com.promote.repo.FacultyAssignmentRepository;
import com.promote.repo.SubmissionRepository;
import com.promote.security.AuthUser;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class DashboardController {
    public record Summary(long totalExams, long totalAnswerSheets, long evaluatedSheets, long pendingReviews) { }

    private final ExamRepository exams;
    private final FacultyAssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final NamedParameterJdbcTemplate jdbc;

    public DashboardController(ExamRepository exams, FacultyAssignmentRepository assignments, SubmissionRepository submissions, NamedParameterJdbcTemplate jdbc) {
        this.exams = exams; this.assignments = assignments; this.submissions = submissions; this.jdbc = jdbc;
    }

    /** Real aggregates straight from the database. Faculty only count exams of subjects assigned to them. */
    @GetMapping("/summary")
    public Summary summary(@AuthenticationPrincipal AuthUser me) {
        List<Long> ids;
        if (me.isFaculty()) {
            List<Long> subjectIds = assignments.subjectIdsOf(me.id());
            ids = subjectIds.isEmpty() ? List.of() : exams.activeIdsForSubjects(subjectIds);
        } else {
            ids = exams.activeIds();
        }
        if (ids.isEmpty()) return new Summary(0, 0, 0, 0);
        long pending = jdbc.queryForObject(
                "select count(*) from question_evaluations qe "
                        + "join answer_sheet_submissions s on s.id = qe.submission_id "
                        + "where s.exam_id in (:ids) "
                        + "and qe.status = 'pending_review' "
                        + "and qe.job_id = (select max(qe2.job_id) from question_evaluations qe2 where qe2.submission_id = qe.submission_id)",
                new MapSqlParameterSource("ids", ids), Long.class);
        return new Summary(ids.size(), submissions.countByExamIdIn(ids), submissions.countByExamIdInAndStatusIn(ids, List.of("evaluated", "published", "reviewed")), pending);
    }
}
