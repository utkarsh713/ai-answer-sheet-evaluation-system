package com.promote.upload;

import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.common.PageOut;
import com.promote.domain.*;
import com.promote.exam.ExamService;
import com.promote.repo.*;
import com.promote.security.AuthUser;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UploadService {
    public record PaperOut(Long examId, String originalName, String mime, long size, String sha256) { }
    public record PaperInfoOut(Long examId, String originalName, boolean uploaded) { }
    public record SubmissionOut(Long id, Long examId, String enrollmentNo, int attempt, String originalName, String mime, String status, String error, LocalDateTime createdAt) { }
    public record PaperRecord(Long examId, String examTitle, String subjectName, double maxMarks, String originalName, String status) { }
    public record AnswerSheetRecord(Long submissionId, Long examId, String examTitle, String subjectName, double maxMarks, String studentName, String enrollmentNo, String originalName, String mime, String status, LocalDateTime uploadedAt) { }
    public record UploadedRecordsOut(List<PaperRecord> questionPapers, List<AnswerSheetRecord> answerSheets) { }

    private final ExamService examService;
    private final ExamRepository exams;
    private final SubjectRepository subjects;
    private final StudentProfileRepository students;
    private final SubmissionRepository submissions;
    private final StorageService storage;
    private final AuditService audit;
    private final UserRepository users;

    public UploadService(ExamService examService, ExamRepository exams, SubjectRepository subjects, StudentProfileRepository students,
                         SubmissionRepository submissions, StorageService storage, AuditService audit, UserRepository users) {
        this.examService = examService; this.exams = exams; this.subjects = subjects; this.students = students;
        this.submissions = submissions; this.storage = storage; this.audit = audit; this.users = users;
    }

    static String cleanName(String n) {
        String base = n == null ? "file" : n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
        base = base.replaceAll("[^\\w.\\- ]", "_");
        return base.length() > 120 ? base.substring(0, 120) : base;
    }

    public PaperOut uploadPaper(Long examId, AuthUser u, MultipartFile file) {
        Exam e = examService.getAccessible(examId, u);
        examService.requireEditable(e);
        StorageService.Stored s = storage.store(file, "exams/" + e.getId() + "/paper");
        String old = e.getQuestionPaperPath();
        e.setQuestionPaperPath(s.key());
        e.setQuestionPaperOriginalName(cleanName(file.getOriginalFilename()));
        exams.saveAndFlush(e);
        audit.log(u.id(), "question_paper.upload", "exam", e.getId(), Map.of("sha256", s.sha256()));
        if (old != null) storage.remove(old);
        return new PaperOut(e.getId(), cleanName(file.getOriginalFilename()), s.mime(), s.size(), s.sha256());
    }

    public PaperInfoOut paperInfo(Long examId, AuthUser u) {
        Exam e = examService.getAccessible(examId, u);
        return new PaperInfoOut(
            e.getId(),
            e.getQuestionPaperOriginalName(),
            e.getQuestionPaperPath() != null
        );
    }

    public java.nio.file.Path paperFile(Long examId, AuthUser u) {
        Exam e = examService.getAccessible(examId, u);
        if (e.getQuestionPaperPath() == null) throw ApiException.notFound("Question paper");
        return storage.resolve(e.getQuestionPaperPath());
    }

    public SubmissionOut uploadSubmission(Long examId, AuthUser u, String enrollmentNo, MultipartFile file) {
        Exam e = examService.getAccessible(examId, u);
        if (!u.isAdmin()) {
            throw ApiException.forbidden("Only authorized university examination administrators can upload physical answer sheets");
        }
        if ("archived".equals(e.getStatus())) throw ApiException.conflict("Archived examinations cannot accept submissions");
        if (enrollmentNo == null || enrollmentNo.isBlank()) throw ApiException.unprocessable("enrollment_no is required");
        StudentProfile sp = students.findByEnrollmentNo(enrollmentNo.trim())
                .orElseThrow(() -> ApiException.notFound("Verified student account with enrollment number " + enrollmentNo.trim()));
        Long programOfExam = subjects.findById(e.getSubjectId()).map(Subject::getProgramId).orElse(null);
        if (!sp.getProgramId().equals(programOfExam)) throw ApiException.unprocessable("Student is not enrolled in the program this examination belongs to");

        StorageService.Stored s = storage.store(file, "exams/" + e.getId() + "/sheets");
        try {
            if (submissions.existsByExamIdAndStudentId(e.getId(), sp.getId())) throw ApiException.conflict("A submission for this student and examination already exists");
            if (submissions.existsByExamIdAndSha256(e.getId(), s.sha256())) throw ApiException.conflict("This exact file was already uploaded for this examination (possible wrong-student upload)");
            AnswerSheetSubmission a = new AnswerSheetSubmission();
            a.setExamId(e.getId()); a.setStudentId(sp.getId()); a.setAttempt(1); a.setOriginalName(cleanName(file.getOriginalFilename()));
            a.setStoredPath(s.key()); a.setSha256(s.sha256()); a.setMime(s.mime()); a.setSizeBytes(s.size()); a.setStatus("uploaded"); a.setUploadedBy(u.id());
            submissions.saveAndFlush(a);
            audit.log(u.id(), "submission.upload", "submission", a.getId(), Map.of("exam_id", e.getId(), "enrollment_no", sp.getEnrollmentNo()));
            return out(a, sp.getEnrollmentNo());
        } catch (ApiException | DataIntegrityViolationException ex) {
            storage.remove(s.key());   // do not keep an orphan file when the record was rejected
            if (ex instanceof DataIntegrityViolationException) throw ApiException.conflict("A submission for this student and examination already exists");
            throw (ApiException) ex;
        }
    }

    public SubmissionOut uploadStudentSubmission(Long examId, AuthUser u, MultipartFile file) {
        if (!u.isStudent()) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Student access only");
        }

        Exam e = exams.findById(examId)
                .orElseThrow(() -> ApiException.notFound("Examination"));

        if (!"scheduled".equals(e.getStatus())) {
            throw ApiException.conflict("Only scheduled examinations accept student submissions");
        }

        StudentProfile sp = students.findByUserId(u.id())
                .orElseThrow(() -> ApiException.notFound("Student profile"));

        Subject subject = subjects.findById(e.getSubjectId())
                .orElseThrow(() -> ApiException.notFound("Subject"));

        if (!sp.getProgramId().equals(subject.getProgramId())
                || sp.getSemester() != subject.getSemester()) {
            throw ApiException.notFound("Examination");
        }

        if (submissions.existsByExamIdAndStudentId(e.getId(), sp.getId())) {
            throw ApiException.conflict("You have already submitted an answer sheet for this examination");
        }

        StorageService.Stored s = storage.store(file, "exams/" + e.getId() + "/sheets");

        try {
            if (submissions.existsByExamIdAndSha256(e.getId(), s.sha256())) {
                throw ApiException.conflict("This exact file has already been uploaded for this examination");
            }

            AnswerSheetSubmission a = new AnswerSheetSubmission();
            a.setExamId(e.getId());
            a.setStudentId(sp.getId());
            a.setAttempt(1);
            a.setOriginalName(cleanName(file.getOriginalFilename()));
            a.setStoredPath(s.key());
            a.setSha256(s.sha256());
            a.setMime(s.mime());
            a.setSizeBytes(s.size());
            a.setStatus("uploaded");
            a.setUploadedBy(u.id());

            submissions.saveAndFlush(a);
            audit.log(u.id(), "student.submission.upload", "submission", a.getId(),
                    Map.of("exam_id", e.getId()));

            return out(a, sp.getEnrollmentNo());

        } catch (ApiException | DataIntegrityViolationException ex) {
            storage.remove(s.key());

            if (ex instanceof DataIntegrityViolationException) {
                throw ApiException.conflict("A submission for this examination already exists");
            }

            throw (ApiException) ex;
        }
    }
    public PageOut<SubmissionOut> listSubmissions(Long examId, AuthUser u, int page, int size) {
        Exam e = examService.getAccessible(examId, u);
        int sz = Math.min(Math.max(size, 1), 100), pg = Math.max(page, 1);
        Page<AnswerSheetSubmission> r = submissions.findByExamId(e.getId(), PageRequest.of(pg - 1, sz, Sort.by(Sort.Order.desc("id"))));
        List<SubmissionOut> items = r.getContent().stream()
                .map(a -> out(a, students.findById(a.getStudentId()).map(StudentProfile::getEnrollmentNo).orElse("?"))).toList();
        return new PageOut<>(items, r.getTotalElements(), pg, sz);
    }

    public UploadedRecordsOut listUploadedRecords(AuthUser u) {
        if (!u.isAdmin()) throw ApiException.forbidden("Admin access only");

        Map<Long, Subject> subjectMap = subjects.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(Subject::getId, x -> x));
        Map<Long, StudentProfile> studentMap = students.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(StudentProfile::getId, x -> x));
        Map<Long, User> userMap = users.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(User::getId, x -> x));

        List<Exam> examList = exams.findAll(Sort.by(Sort.Order.desc("id")));
        Map<Long, Exam> examMap = examList.stream()
                .collect(java.util.stream.Collectors.toMap(Exam::getId, x -> x));

        List<PaperRecord> papers = examList.stream()
                .filter(e -> e.getQuestionPaperPath() != null)
                .map(e -> {
                    Subject subject = subjectMap.get(e.getSubjectId());
                    return new PaperRecord(
                            e.getId(), e.getTitle(),
                            subject == null ? "—" : subject.getName(),
                            e.getMaxMarks(), e.getQuestionPaperOriginalName(), e.getStatus());
                }).toList();

        List<AnswerSheetRecord> sheets = submissions.findAll(Sort.by(Sort.Order.desc("id"))).stream()
                .map(a -> {
                    Exam exam = examMap.get(a.getExamId());
                    StudentProfile student = studentMap.get(a.getStudentId());
                    User studentUser = student == null ? null : userMap.get(student.getUserId());
                    Subject subject = exam == null ? null : subjectMap.get(exam.getSubjectId());

                    return new AnswerSheetRecord(
                            a.getId(),
                            a.getExamId(),
                            exam == null ? "—" : exam.getTitle(),
                            subject == null ? "—" : subject.getName(),
                            exam == null ? 0.0 : exam.getMaxMarks(),
                            studentUser == null ? "—" : studentUser.getFullName(),
                            student == null ? "—" : student.getEnrollmentNo(),
                            a.getOriginalName(),
                            a.getMime(),
                            a.getStatus(),
                            a.getCreatedAt());
                }).toList();

        return new UploadedRecordsOut(papers, sheets);
    }

    public record FileRef(java.nio.file.Path path, String mime) { }

    public FileRef submissionFile(Long examId, Long sid, AuthUser u) {
        Exam e = examService.getAccessible(examId, u);
        AnswerSheetSubmission a = submissions.findById(sid).filter(x -> x.getExamId().equals(e.getId())).orElseThrow(() -> ApiException.notFound("Submission"));
        return new FileRef(storage.resolve(a.getStoredPath()), a.getMime());
    }

    private static SubmissionOut out(AnswerSheetSubmission a, String enrollment) {
        return new SubmissionOut(a.getId(), a.getExamId(), enrollment, a.getAttempt(), a.getOriginalName(), a.getMime(), a.getStatus(), a.getError(), a.getCreatedAt());
    }
}
