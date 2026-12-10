package com.promote.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.promote.common.ApiException;
import com.promote.config.PromoteProperties;
import com.promote.domain.AnswerSheetSubmission;
import com.promote.domain.Exam;
import com.promote.exam.ExamService;
import com.promote.repo.SubmissionRepository;
import com.promote.security.AuthUser;
import com.promote.upload.StorageService;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import org.springframework.http.*;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClientException;

@Service
public class AiEvaluationService {
    private final RestClient client;
    private final String aiBaseUrl;
    private final ExamService exams;
    private final SubmissionRepository submissions;
    private final StorageService storage;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AiEvaluationService(PromoteProperties props, RestClient.Builder builder, ExamService exams,
            SubmissionRepository submissions, StorageService storage,
            JdbcTemplate jdbc, ObjectMapper mapper) {
        this.aiBaseUrl = props.aiServiceUrl().replaceAll("/+$", "");
        this.client = builder.baseUrl(this.aiBaseUrl).build();
        this.exams = exams; this.submissions = submissions; this.storage = storage;
        this.jdbc = jdbc; this.mapper = mapper;
    }

    public Map<String, Object> evaluate(Long examId, Long submissionId, String language, AuthUser user) {
        Exam exam = exams.getAccessible(examId, user);
        if (!Set.of("eng", "hin", "eng+hin").contains(language)) throw ApiException.unprocessable("language must be eng, hin or eng+hin");
        if (exam.getQuestionPaperPath() == null) throw ApiException.conflict("Upload the question paper before starting AI evaluation");
        AnswerSheetSubmission submission = submissions.findById(submissionId)
                .filter(s -> s.getExamId().equals(examId)).orElseThrow(() -> ApiException.notFound("Answer sheet submission"));
        if (!"uploaded".equals(submission.getStatus()) && !"failed".equals(submission.getStatus()) && !"needs_review".equals(submission.getStatus()))
            throw ApiException.conflict("Submission is already being processed or evaluated");

        Long jobId = createJob(examId, user.id());
        jdbc.update("UPDATE answer_sheet_submissions SET status='processing', error=NULL WHERE id=?", submissionId);
        try {
            String questionDoc = uploadToAi(storage.resolve(exam.getQuestionPaperPath()));
            String answerDoc = uploadToAi(storage.resolve(submission.getStoredPath()));
            Map<String, Object> request = Map.of(
                    "question_paper_document_id", questionDoc,
                    "answer_sheet_document_id", answerDoc,
                    "language", language);
            Map<String, Object> aiResult = postJsonToAi(request);
            if (aiResult == null) throw new IllegalStateException("AI service returned an empty response");
            @SuppressWarnings("unchecked") Map<String, Object> evaluation = (Map<String, Object>) aiResult.get("evaluation");
            if (evaluation == null) throw new IllegalStateException("AI response did not contain evaluation data");
            int stored = persistQuestionEvaluations(jobId, submissionId, examId, evaluation);
            if (stored == 0) throw ApiException.unprocessable("AI returned questions, but none matched the exam's configured question numbers. Configure exam questions (for example Q1, Q2) before evaluation.");
            jdbc.update("UPDATE evaluation_jobs SET status='needs_review', total=?, completed=?, failed=0 WHERE id=?",
                    number(evaluation.get("total_questions")), stored, jobId);
            jdbc.update("UPDATE answer_sheet_submissions SET status='needs_review', error=NULL WHERE id=?", submissionId);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("job_id", jobId); out.put("submission_id", submissionId); out.put("status", "needs_review");
            out.put("faculty_approval_required", true); out.put("stored_question_evaluations", stored); out.put("ai_result", aiResult);
            return out;
        } catch (RestClientException ex) {
            fail(jobId, submissionId, "AI service request failed: " + safeMessage(ex));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI service is unavailable or rejected the request. Check FastAPI health, API keys and service logs.");
        } catch (RuntimeException ex) {
            fail(jobId, submissionId, safeMessage(ex));
            throw ex instanceof ApiException ? ex : new ApiException(HttpStatus.BAD_GATEWAY, "AI evaluation failed: " + safeMessage(ex));
        }
    }

    private Map<String, Object> postJsonToAi(Map<String, Object> request) {
        java.net.HttpURLConnection connection = null;

        try {
            byte[] requestBody = mapper.writeValueAsBytes(request);

            URL url = new URL(aiBaseUrl + "/api/v1/evaluation/evaluate");
            connection = (java.net.HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(300000);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setFixedLengthStreamingMode(requestBody.length);

            try (java.io.OutputStream output = connection.getOutputStream()) {
                output.write(requestBody);
            }

            int status = connection.getResponseCode();
            java.io.InputStream responseStream =
                    status >= 200 && status < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseBody = "";
            if (responseStream != null) {
                try (responseStream) {
                    responseBody = new String(
                            responseStream.readAllBytes(),
                            java.nio.charset.StandardCharsets.UTF_8);
                }
            }

            if (status < 200 || status >= 300) {
                throw new IllegalStateException(
                        "AI evaluation rejected (HTTP " + status + "): " + responseBody);
            }

            return mapper.readValue(responseBody, Map.class);

        } catch (java.io.IOException ex) {
            throw new IllegalStateException(
                    "AI evaluation request failed: " + Objects.toString(
                            ex.getMessage(), ex.getClass().getSimpleName()), ex);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
    private String uploadToAi(Path file) {
        java.net.HttpURLConnection connection = null;

        try {
            if (!java.nio.file.Files.isRegularFile(file)) {
                throw new IllegalStateException("AI upload file not found: " + file);
            }

            String boundary = "----PROMOTE-" + java.util.UUID.randomUUID();
            String filename = file.getFileName().toString()
                    .replace("\\", "_")
                    .replace("\"", "_")
                    .replace("\r", "_")
                    .replace("\n", "_");

            String header = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: application/octet-stream\r\n\r\n";

            String footer = "\r\n--" + boundary + "--\r\n";

            URL url = new URL(aiBaseUrl + "/api/v1/documents/upload");
            connection = (java.net.HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(120000);
            connection.setRequestProperty(
                    "Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setRequestProperty("Accept", "application/json");

            try (java.io.OutputStream output = connection.getOutputStream()) {
                output.write(header.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                java.nio.file.Files.copy(file, output);
                output.write(footer.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }

            int status = connection.getResponseCode();
            java.io.InputStream responseStream =
                    status >= 200 && status < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseBody = "";
            if (responseStream != null) {
                try (responseStream) {
                    responseBody = new String(
                            responseStream.readAllBytes(),
                            java.nio.charset.StandardCharsets.UTF_8);
                }
            }

            if (status < 200 || status >= 300) {
                throw new IllegalStateException(
                        "AI upload rejected (HTTP " + status + "): " + responseBody);
            }

            Map<?, ?> result = mapper.readValue(responseBody, Map.class);
            Object id = result == null ? null : result.get("document_id");

            if (id == null || id.toString().isBlank()) {
                throw new IllegalStateException(
                        "AI document upload did not return document_id. Response: " + responseBody);
            }

            return id.toString();

        } catch (java.io.IOException ex) {
            throw new IllegalStateException(
                    "AI document upload failed: " + Objects.toString(
                            ex.getMessage(), ex.getClass().getSimpleName()), ex);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
    private Long createJob(Long examId, Long userId) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("INSERT INTO evaluation_jobs (exam_id,status,total,completed,failed,created_by) VALUES (?,'processing',0,0,0,?)", new String[]{"id"});
            ps.setLong(1, examId); ps.setLong(2, userId); return ps;
        }, key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    @SuppressWarnings("unchecked")
    private int persistQuestionEvaluations(Long jobId, Long submissionId, Long examId, Map<String, Object> evaluation) {
        List<Map<String, Object>> rows = (List<Map<String, Object>>) evaluation.getOrDefault("question_evaluations", List.of());
        List<Map<String, Object>> examQuestions = jdbc.queryForList("SELECT id, number FROM exam_questions WHERE exam_id=?", examId);
        Map<String, Long> ids = new HashMap<>();
        for (Map<String, Object> q : examQuestions) ids.put(normalize(q.get("number")), ((Number) q.get("id")).longValue());
        int count = 0;
        for (Map<String, Object> row : rows) {
            Long questionId = ids.get(normalize(row.get("question_number")));
            if (questionId == null) continue; // Do not attach AI output to the wrong question.
            double marks = row.get("awarded_marks") instanceof Number n ? n.doubleValue() : 0d;
            String status = "pending_review";
            String meta = json(row);
            String confidenceLabel = Objects.toString(row.get("confidence"), "not_assessed")
                    .toLowerCase(Locale.ROOT);
            Double confidence = switch (confidenceLabel) {
                case "high" -> 0.90d;
                case "medium" -> 0.65d;
                case "low" -> 0.35d;
                default -> null;
            };
            jdbc.update("INSERT INTO question_evaluations (job_id,submission_id,question_id,suggested_marks,feedback,rubric_matches,eval_confidence,model_meta,status) VALUES (?,?,?,?,?,?,?,?,?)",
                    jobId, submissionId, questionId, marks, Objects.toString(row.get("feedback"), ""),
                    json(row.getOrDefault("strengths", List.of())),
                    confidence, meta, status);
            count++;
        }
        return count;
    }

    private void fail(Long jobId, Long submissionId, String message) {
        jdbc.update("UPDATE evaluation_jobs SET status='failed', failed=GREATEST(total,1) WHERE id=?", jobId);
        jdbc.update("UPDATE answer_sheet_submissions SET status='failed', error=? WHERE id=?", message.substring(0, Math.min(1500, message.length())), submissionId);
    }
    private String json(Object value) { try { return mapper.writeValueAsString(value); } catch (Exception ex) { throw new IllegalStateException("Could not serialize AI result", ex); } }
    private static String normalize(Object value) { return Objects.toString(value, "").toUpperCase().replaceAll("[^A-Z0-9]", "").replaceFirst("^Q(?=\\d)", ""); }
    private static int number(Object value) { return value instanceof Number n ? n.intValue() : 0; }
    private static String safeMessage(Exception ex) { String m = ex.getMessage(); return m == null ? ex.getClass().getSimpleName() : m; }

}
