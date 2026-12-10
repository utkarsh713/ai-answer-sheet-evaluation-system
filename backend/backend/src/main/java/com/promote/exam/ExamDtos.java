package com.promote.exam;

import com.promote.domain.Exam;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Request/response shapes for the exam endpoints (entities are never returned directly). */
public final class ExamDtos {
    private ExamDtos() { }

    public record ExamIn(
            @NotBlank @Size(min = 3, max = 200) String title,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}", message = "must look like 2024-25") String session,
            @NotNull Long subjectId,
            @NotNull @FutureOrPresent(message = "Exam date cannot be in the past") LocalDate examDate,
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000") Double maxMarks,
            @NotNull @Min(1) @Max(600) Integer durationMinutes,
            @Pattern(regexp = "draft|scheduled") String status) { }

    public record ExamPatch(
            @Size(min = 3, max = 200) String title, @FutureOrPresent(message = "Exam date cannot be in the past") LocalDate examDate,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000") Double maxMarks,
            @Min(1) @Max(600) Integer durationMinutes, @Pattern(regexp = "draft|scheduled") String status) { }

    public record KeyIn(@NotBlank String answerText, List<String> variants, List<String> concepts) { }

    public record RubricIn(@NotEmpty List<Map<String, Object>> criteria, Map<String, Object> partialCredit) { }

    public record QuestionIn(
            @NotBlank @Size(max = 20) String number, @NotBlank @Size(min = 3) String text,
            @NotNull @DecimalMin(value = "0", inclusive = false) Double maxMarks,
            @Pattern(regexp = "descriptive|numerical|program|diagram|mcq") String answerFormat,
            @DecimalMin("0") Double negativeMarks, @Valid KeyIn answerKey, @Valid RubricIn rubric) { }

    public record KeyOut(String answerText, List<String> variants, List<String> concepts) { }
    public record RubricOut(List<Map<String, Object>> criteria, Map<String, Object> partialCredit) { }
    public record QuestionOut(Long id, String number, String text, double maxMarks, String answerFormat, double negativeMarks, KeyOut answerKey, RubricOut rubric) { }

    public record ExamOut(Long id, String title, String session, Long subjectId, LocalDate examDate, double maxMarks, int durationMinutes,
                          String status, boolean hasQuestionPaper, Long createdBy, LocalDateTime createdAt) {
        public static ExamOut of(Exam e) {
            return new ExamOut(e.getId(), e.getTitle(), e.getSession(), e.getSubjectId(), e.getExamDate(), e.getMaxMarks(),
                    e.getDurationMinutes(), e.getStatus(), e.getQuestionPaperPath() != null, e.getCreatedBy(), e.getCreatedAt());
        }
    }

    /** Same fields as ExamOut plus the questions (flat JSON, as the React app expects). */
    public record ExamDetail(Long id, String title, String session, Long subjectId, LocalDate examDate, double maxMarks, int durationMinutes,
                             String status, boolean hasQuestionPaper, Long createdBy, LocalDateTime createdAt, List<QuestionOut> questions) {
        public static ExamDetail of(ExamOut e, List<QuestionOut> qs) {
            return new ExamDetail(e.id(), e.title(), e.session(), e.subjectId(), e.examDate(), e.maxMarks(), e.durationMinutes(),
                    e.status(), e.hasQuestionPaper(), e.createdBy(), e.createdAt(), qs);
        }
    }
    public record Readiness(boolean ready, List<String> issues) { }
}
