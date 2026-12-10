package com.promote.exam;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.common.PageOut;
import com.promote.domain.*;
import com.promote.exam.ExamDtos.*;
import com.promote.repo.*;
import com.promote.security.AuthUser;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExamService {
    private final ExamRepository exams;
    private final ExamQuestionRepository questions;
    private final AnswerKeyRepository keys;
    private final MarkingRubricRepository rubrics;
    private final SubjectRepository subjects;
    private final FacultyAssignmentRepository assignments;
    private final AuditService audit;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;

    public ExamService(ExamRepository exams, ExamQuestionRepository questions, AnswerKeyRepository keys, MarkingRubricRepository rubrics,
                       SubjectRepository subjects, FacultyAssignmentRepository assignments, AuditService audit, ObjectMapper json, JdbcTemplate jdbc) {
        this.exams = exams; this.questions = questions; this.keys = keys; this.rubrics = rubrics;
        this.subjects = subjects; this.assignments = assignments; this.audit = audit; this.json = json; this.jdbc = jdbc;
    }

    static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

    /**
     * The one access rule for an exam: admins see every exam, faculty only exams of subjects assigned to them.
     * Anything else is reported as "not found" so the response does not reveal that the exam exists.
     */
    public Exam getAccessible(Long id, AuthUser u) {
        Exam e = exams.findById(id).orElseThrow(() -> ApiException.notFound("Examination"));
        boolean ok = u.isAdmin() || (u.isFaculty() && assignments.existsByUserIdAndSubjectId(u.id(), e.getSubjectId()));
        if (!ok) throw ApiException.notFound("Examination");
        return e;
    }

    @Transactional
    public ExamOut create(AuthUser admin, ExamIn in) {
        validateExamDate(in.examDate());
        if (!subjects.existsById(in.subjectId())) throw ApiException.unprocessable("Unknown subject_id");
        Exam e = new Exam();
        e.setTitle(in.title().trim()); e.setSession(in.session()); e.setSubjectId(in.subjectId()); e.setExamDate(in.examDate());
        e.setMaxMarks(in.maxMarks()); e.setDurationMinutes(in.durationMinutes()); e.setStatus(in.status() == null ? "draft" : in.status());
        e.setCreatedBy(admin.id());
        exams.saveAndFlush(e);
        audit.log(admin.id(), "exam.create", "exam", e.getId(), Map.of());
        return ExamOut.of(e);
    }

    @Transactional(readOnly = true)
    public PageOut<ExamOut> list(AuthUser u, int page, int size, String status, Long subjectId) {
        int sz = Math.min(Math.max(size, 1), 100), pg = Math.max(page, 1);
        List<Long> allowed = null;
        if (u.isFaculty()) {
            allowed = assignments.subjectIdsOf(u.id());
            if (allowed.isEmpty()) return new PageOut<>(List.of(), 0, pg, sz);
        }
        final List<Long> allow = allowed;
        Specification<Exam> spec = (root, q, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status));
            else p.add(cb.notEqual(root.get("status"), "archived"));
            if (subjectId != null) p.add(cb.equal(root.get("subjectId"), subjectId));
            if (allow != null) p.add(root.get("subjectId").in(allow));
            return cb.and(p.toArray(new Predicate[0]));
        };
        Page<Exam> r = exams.findAll(spec, PageRequest.of(pg - 1, sz, Sort.by(Sort.Order.desc("examDate"), Sort.Order.desc("id"))));
        return new PageOut<>(r.getContent().stream().map(ExamOut::of).toList(), r.getTotalElements(), pg, sz);
    }

    @Transactional(readOnly = true)
    public ExamDetail detail(Long id, AuthUser u) {
        Exam e = getAccessible(id, u);
        return ExamDetail.of(ExamOut.of(e), questions.findByExamIdOrderById(e.getId()).stream().map(this::toOut).toList());
    }

    @Transactional
    public ExamOut update(Long id, AuthUser admin, ExamPatch p) {
        Exam e = getAccessible(id, admin);
                if (p.examDate() != null) validateExamDate(p.examDate());
if (p.maxMarks() != null && p.maxMarks() < questions.totalMarks(e.getId())) {
            throw ApiException.unprocessable("max_marks is below the total of configured question marks");
        }
        if (p.title() != null) e.setTitle(p.title().trim());
        if (p.examDate() != null) e.setExamDate(p.examDate());
        if (p.maxMarks() != null) e.setMaxMarks(p.maxMarks());
        if (p.durationMinutes() != null) e.setDurationMinutes(p.durationMinutes());
        if (p.status() != null) e.setStatus(p.status());
        exams.saveAndFlush(e);
        audit.log(admin.id(), "exam.update", "exam", e.getId(), Map.of());
        return ExamOut.of(e);
    }

    @Transactional
    public ExamOut archive(Long id, AuthUser admin) {
        Exam e = getAccessible(id, admin);
        e.setStatus("archived");
        exams.saveAndFlush(e);
        audit.log(admin.id(), "exam.archive", "exam", e.getId(), Map.of());
        return ExamOut.of(e);
    }
    @Transactional
    public ExamOut restore(Long id, AuthUser admin) {
        Exam e = getAccessible(id, admin);
        if (!"archived".equals(e.getStatus())) {
            throw ApiException.conflict("Only archived examinations can be restored");
        }
        validateExamDate(e.getExamDate());
        e.setStatus("scheduled");
        exams.saveAndFlush(e);
        audit.log(admin.id(), "exam.restore", "exam", e.getId(), Map.of());
        return ExamOut.of(e);
    }

    private void validateExamDate(java.time.LocalDate date) {
        java.time.LocalDate today = java.time.LocalDate.now(
            java.time.ZoneId.of("Asia/Kolkata")
        );
        if (date == null || date.isBefore(today)) {
            throw ApiException.unprocessable(
                "Exam date cannot be in the past. Select today or a future date."
            );
        }
    }

    @Transactional
    public void delete(Long id, AuthUser admin) {
        Exam e = getAccessible(id, admin);

        if (!"archived".equals(e.getStatus())) {
            throw ApiException.conflict(
                    "Only archived examinations can be permanently deleted. Archive the examination first.");
        }

        boolean hasQuestions = !questions.findByExamIdOrderById(id).isEmpty();
        long submissions = jdbc.queryForObject(
                "select count(*) from answer_sheet_submissions where exam_id = ?",
                Long.class, id);
        long jobs = jdbc.queryForObject(
                "select count(*) from evaluation_jobs where exam_id = ?",
                Long.class, id);

        if (hasQuestions || submissions > 0 || jobs > 0) {
            throw ApiException.conflict(
                    "This examination has linked questions, answer sheets, or evaluation jobs. Archive it instead.");
        }

        exams.delete(e);
        exams.flush();
        audit.log(admin.id(), "exam.delete", "exam", id, Map.of("title", e.getTitle()));
    }

    public void requireEditable(Exam e) {
        if ("archived".equals(e.getStatus())) throw ApiException.conflict("Archived examinations cannot be edited");
    }

    @Transactional
    public QuestionOut addQuestion(Long examId, AuthUser u, QuestionIn in) {
        Exam e = getAccessible(examId, u);
        requireEditable(e);
        if (questions.existsByExamIdAndNumber(e.getId(), in.number())) throw ApiException.conflict("Question " + in.number() + " already exists");
        double neg = in.negativeMarks() == null ? 0 : in.negativeMarks();
        if (neg > in.maxMarks()) throw ApiException.unprocessable("negative_marks cannot exceed max_marks");
        double used = questions.totalMarks(e.getId());
        if (used + in.maxMarks() > e.getMaxMarks() + 1e-9) {
            throw ApiException.unprocessable("Question marks total " + fmt(used + in.maxMarks()) + " would exceed the exam maximum " + fmt(e.getMaxMarks()));
        }
        ExamQuestion q = new ExamQuestion();
        q.setExamId(e.getId()); q.setNumber(in.number().trim()); q.setText(in.text()); q.setMaxMarks(in.maxMarks());
        q.setAnswerFormat(in.answerFormat() == null ? "descriptive" : in.answerFormat()); q.setNegativeMarks(neg);
        questions.saveAndFlush(q);
        if (in.answerKey() != null) saveKey(q, in.answerKey());
        if (in.rubric() != null) saveRubric(q, in.rubric());
        audit.log(u.id(), "question.create", "exam_question", q.getId(), Map.of("exam_id", e.getId()));
        return toOut(q);
    }

    @Transactional
    public QuestionOut putKey(Long examId, Long qid, AuthUser u, KeyIn in) {
        ExamQuestion q = questionOf(examId, qid, u);
        saveKey(q, in);
        audit.log(u.id(), "answer_key.set", "exam_question", q.getId(), Map.of());
        return toOut(q);
    }

    @Transactional
    public QuestionOut putRubric(Long examId, Long qid, AuthUser u, RubricIn in) {
        ExamQuestion q = questionOf(examId, qid, u);
        saveRubric(q, in);
        audit.log(u.id(), "rubric.set", "exam_question", q.getId(), Map.of());
        return toOut(q);
    }

    @Transactional(readOnly = true)
    public Readiness readiness(Long examId, AuthUser u) {
        Exam e = getAccessible(examId, u);
        List<ExamQuestion> qs = questions.findByExamIdOrderById(e.getId());
        List<String> issues = new ArrayList<>();
        if (qs.isEmpty()) issues.add("No questions configured");
        double total = 0;
        for (ExamQuestion q : qs) {
            total += q.getMaxMarks();
            if (keys.findByQuestionId(q.getId()).isEmpty()) issues.add(q.getNumber() + ": missing answer key");
            if (rubrics.findByQuestionId(q.getId()).isEmpty()) issues.add(q.getNumber() + ": missing marking rubric");
        }
        if (!qs.isEmpty() && Math.abs(total - e.getMaxMarks()) > 1e-9) {
            issues.add("Question marks total " + fmt(total) + ", exam maximum is " + fmt(e.getMaxMarks()));
        }
        return new Readiness(issues.isEmpty(), issues);
    }

    private ExamQuestion questionOf(Long examId, Long qid, AuthUser u) {
        Exam e = getAccessible(examId, u);
        requireEditable(e);
        ExamQuestion q = questions.findById(qid).orElseThrow(() -> ApiException.notFound("Question"));
        if (!q.getExamId().equals(e.getId())) throw ApiException.notFound("Question");
        return q;
    }

    private void saveKey(ExamQuestion q, KeyIn in) {
        AnswerKey k = keys.findByQuestionId(q.getId()).orElseGet(AnswerKey::new);
        k.setQuestionId(q.getId()); k.setAnswerText(in.answerText());
        k.setVariants(write(in.variants() == null ? List.of() : in.variants()));
        k.setConcepts(write(in.concepts() == null ? List.of() : in.concepts()));
        keys.saveAndFlush(k);
    }

    private void saveRubric(ExamQuestion q, RubricIn in) {
        double points = 0;
        for (Map<String, Object> c : in.criteria()) {
            Object m = c.get("marks");
            if (!(m instanceof Number n) || n.doubleValue() < 0) throw ApiException.unprocessable("Every rubric criterion needs a non-negative numeric 'marks'");
            points += n.doubleValue();
        }
        if (points > q.getMaxMarks() + 1e-9) {
            throw ApiException.unprocessable("Rubric criteria total " + fmt(points) + " exceeds question maximum " + fmt(q.getMaxMarks()));
        }
        MarkingRubric r = rubrics.findByQuestionId(q.getId()).orElseGet(MarkingRubric::new);
        r.setQuestionId(q.getId()); r.setCriteria(write(in.criteria()));
        r.setPartialCredit(write(in.partialCredit() == null ? Map.of() : in.partialCredit()));
        rubrics.saveAndFlush(r);
    }

    private QuestionOut toOut(ExamQuestion q) {
        KeyOut key = keys.findByQuestionId(q.getId()).map(k -> new KeyOut(k.getAnswerText(), readList(k.getVariants()), readList(k.getConcepts()))).orElse(null);
        RubricOut rub = rubrics.findByQuestionId(q.getId()).map(r -> new RubricOut(
                read(r.getCriteria(), new TypeReference<List<Map<String, Object>>>() { }, List.of()),
                read(r.getPartialCredit(), new TypeReference<Map<String, Object>>() { }, Map.of()))).orElse(null);
        return new QuestionOut(q.getId(), q.getNumber(), q.getText(), q.getMaxMarks(), q.getAnswerFormat(), q.getNegativeMarks(), key, rub);
    }

    private String write(Object o) {
        try { return json.writeValueAsString(o); }
        catch (JsonProcessingException e) { throw ApiException.unprocessable("Invalid JSON content"); }
    }

    private List<String> readList(String s) { return read(s, new TypeReference<List<String>>() { }, List.of()); }

    private <T> T read(String s, TypeReference<T> type, T fallback) {
        if (s == null || s.isBlank()) return fallback;
        try { return json.readValue(s, type); }
        catch (JsonProcessingException e) { return fallback; }
    }
}
