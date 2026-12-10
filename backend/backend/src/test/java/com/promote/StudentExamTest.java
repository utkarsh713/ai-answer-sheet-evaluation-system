package com.promote;

import com.promote.repo.SubmissionRepository;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StudentExamTest extends ApiTestBase {

    private static final byte[] PDF =
            "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"
                    .getBytes(StandardCharsets.ISO_8859_1);

    @Autowired
    SubmissionRepository submissions;

    private void scheduleExam(int examId, String adminToken) throws Exception {
        mvc.perform(withToken(
                patch("/api/v1/exams/" + examId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"scheduled\"}"),
                adminToken
        )).andExpect(status().isOk());
    }

    @Test
    void studentSeesOnlyScheduledExamsForOwnSemester() throws Exception {
        String admin = token("admin@t.edu");
        String student = token("stu@t.edu");

        int draftExam = createExam(admin, subject1, "100");
        int scheduledExam = createExam(admin, subject2, "100");

        scheduleExam(scheduledExam, admin);

        mvc.perform(withToken(get("/api/v1/student/exams"), student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(scheduledExam))
                .andExpect(jsonPath("$[0].submission_status").doesNotExist());

        assertNotEquals(draftExam, scheduledExam);
    }

    @Test
    void studentCannotUploadPhysicalAnswerSheet() throws Exception {
        String admin = token("admin@t.edu");
        String student = token("stu@t.edu");

        int examId = createExam(admin, subject1, "100");
        scheduleExam(examId, admin);

        MockMultipartFile file = new MockMultipartFile(
                "file", "answer-sheet.pdf", "application/pdf", PDF
        );

        mvc.perform(withToken(
                multipart("/api/v1/student/exams/" + examId + "/submission")
                        .file(file),
                student
        )).andExpect(status().isForbidden());

        assertEquals(0, submissions.count());

        mvc.perform(withToken(get("/api/v1/student/exams"), student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].submission_status").doesNotExist());
    }

    @Test
    void studentEndpointsRejectOtherRolesAndUnauthenticatedUsers() throws Exception {
        mvc.perform(get("/api/v1/student/exams"))
                .andExpect(status().isUnauthorized());

        mvc.perform(withToken(
                get("/api/v1/student/exams"),
                token("admin@t.edu")
        )).andExpect(status().isForbidden());

        mvc.perform(withToken(
                get("/api/v1/student/exams"),
                token("fac@t.edu")
        )).andExpect(status().isForbidden());
    }
}