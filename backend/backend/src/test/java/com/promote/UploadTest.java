package com.promote;

import com.promote.domain.AnswerSheetSubmission;
import com.promote.repo.SubmissionRepository;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UploadTest extends ApiTestBase {
    static final byte[] PDF = "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n".getBytes(StandardCharsets.ISO_8859_1);
    static final byte[] PNG = concat(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, new byte[20], "IEND".getBytes(), new byte[]{1, 2, 3, 4});
    static final byte[] JPG = concat(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, new byte[20], new byte[]{(byte) 0xFF, (byte) 0xD9});
    @Autowired SubmissionRepository submissions;

    static byte[] concat(byte[]... parts) {
        int n = 0; for (byte[] p : parts) n += p.length;
        byte[] out = new byte[n]; int i = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, out, i, p.length); i += p.length; }
        return out;
    }

    ResultActions upload(int eid, String token, byte[] data, String filename, String enrollment) throws Exception {
        return mvc.perform(withToken(multipart("/api/v1/exams/" + eid + "/submissions").file(new MockMultipartFile("file", filename, "application/octet-stream", data))
                .param("enrollment_no", enrollment), token));
    }

    @Test void validPdfPngAndJpegAreAccepted() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        student("s1@t.edu", "E1"); student("s2@t.edu", "E2");
        upload(eid, admin, PDF, "a.pdf", "BCA003").andExpect(status().isCreated()).andExpect(jsonPath("$.mime").value("application/pdf")).andExpect(jsonPath("$.status").value("uploaded"));
        upload(eid, admin, PNG, "a.png", "E1").andExpect(status().isCreated());
        upload(eid, admin, JPG, "a.jpg", "E2").andExpect(status().isCreated());
    }

    @Test void contentNotFilenameDecides() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, "MZ fake executable".getBytes(), "evil.pdf", "BCA003").andExpect(status().isUnsupportedMediaType());
        upload(eid, admin, "plain text".getBytes(), "a.png", "BCA003").andExpect(status().isUnsupportedMediaType());
    }

    @Test void truncatedAndEmptyFilesAreRejected() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, "%PDF-1.4 no end marker".getBytes(), "a.pdf", "BCA003").andExpect(status().isUnprocessableEntity());
        upload(eid, admin, new byte[0], "a.pdf", "BCA003").andExpect(status().isUnprocessableEntity());
    }

    @Test void unknownEnrollmentIsRejected() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, PDF, "a.pdf", "NOPE").andExpect(status().isNotFound());
    }

    @Test void duplicateStudentAndDuplicateFileAreBlocked() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        student("o@t.edu", "BCA004");
        upload(eid, admin, PDF, "a.pdf", "BCA003").andExpect(status().isCreated());
        upload(eid, admin, concat(PDF, " ".getBytes()), "b.pdf", "BCA003").andExpect(status().isConflict());   // same student again
        upload(eid, admin, PDF, "c.pdf", "BCA004").andExpect(status().isConflict());                              // identical bytes, other student
        assertEquals(1, submissions.count());
    }

    @Test void filenameCannotEscapeTheStorageFolder() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, PDF, "../../etc/evil.pdf", "BCA003").andExpect(status().isCreated()).andExpect(jsonPath("$.original_name").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("/"))));
        AnswerSheetSubmission s = submissions.findAll().get(0);
        assertFalse(s.getStoredPath().contains(".."));
        assertTrue(s.getStoredPath().startsWith("exams/" + eid + "/sheets/"));
        assertFalse(s.getStoredPath().contains("evil"));
    }

    @Test void uploadPermissions() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, token("stu@t.edu"), PDF, "a.pdf", "BCA003").andExpect(status().isForbidden());
        upload(eid, token("other@t.edu"), PDF, "a.pdf", "BCA003").andExpect(status().isNotFound());   // faculty of another subject
        upload(eid, null, PDF, "a.pdf", "BCA003").andExpect(status().isUnauthorized());
        upload(eid, token("fac@t.edu"), PDF, "a.pdf", "BCA003").andExpect(status().isForbidden());
    }

    @Test void listAndDownloadAreAuthorised() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, PDF, "a.pdf", "BCA003").andExpect(status().isCreated());
        Integer sid = submissions.findAll().get(0).getId().intValue();
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/submissions"), admin)).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].enrollment_no").value("BCA003"));
        byte[] got = mvc.perform(withToken(get("/api/v1/exams/" + eid + "/submissions/" + sid + "/file"), admin)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(PDF, got);
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/submissions/" + sid + "/file"), token("stu@t.edu"))).andExpect(status().isForbidden());
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/submissions/" + sid + "/file"), token("other@t.edu"))).andExpect(status().isNotFound());
    }

    @Test void questionPaperUploadReplaceAndDownload() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/question-paper"), admin)).andExpect(status().isNotFound());
        mvc.perform(withToken(multipart("/api/v1/exams/" + eid + "/question-paper").file(new MockMultipartFile("file", "q.pdf", "application/pdf", PDF)), admin)).andExpect(status().isCreated());
        mvc.perform(withToken(multipart("/api/v1/exams/" + eid + "/question-paper").file(new MockMultipartFile("file", "q.pdf", "application/pdf", "junk".getBytes())), admin)).andExpect(status().isUnsupportedMediaType());
        assertArrayEquals(PDF, mvc.perform(withToken(get("/api/v1/exams/" + eid + "/question-paper"), admin)).andReturn().getResponse().getContentAsByteArray());
        mvc.perform(withToken(multipart("/api/v1/exams/" + eid + "/question-paper").file(new MockMultipartFile("file", "q.pdf", "application/pdf", PDF)), token("stu@t.edu"))).andExpect(status().isForbidden());
    }

    @Test void dashboardSummaryCountsRealRows() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        upload(eid, admin, PDF, "a.pdf", "BCA003").andExpect(status().isCreated());
        mvc.perform(withToken(get("/api/v1/dashboard/summary"), admin)).andExpect(jsonPath("$.total_exams").value(1)).andExpect(jsonPath("$.total_answer_sheets").value(1))
                .andExpect(jsonPath("$.evaluated_sheets").value(0)).andExpect(jsonPath("$.pending_reviews").value(0));
        mvc.perform(withToken(get("/api/v1/dashboard/summary"), token("other@t.edu"))).andExpect(jsonPath("$.total_exams").value(0));
        mvc.perform(withToken(get("/api/v1/dashboard/summary"), token("stu@t.edu"))).andExpect(status().isForbidden());
    }
}
