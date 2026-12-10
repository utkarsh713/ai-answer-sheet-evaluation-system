package com.promote;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ExamWorkflowTest extends ApiTestBase {
    private static final String Q = "{\"number\":\"%s\",\"text\":\"Explain inheritance in Java.\",\"max_marks\":%s}";

    private void addQuestion(int eid, String token, String number, String marks, int expectedStatus) throws Exception {
        mvc.perform(withToken(post("/api/v1/exams/" + eid + "/questions").contentType(MediaType.APPLICATION_JSON).content(String.format(Q, number, marks)), token))
                .andExpect(status().is(expectedStatus));
    }

    @Test void onlyAdminCreatesExams() throws Exception {
        String body = String.format(EXAM_JSON, subject1, "100");
        for (String who : List.of("fac@t.edu", "stu@t.edu"))
            mvc.perform(withToken(post("/api/v1/exams").contentType(MediaType.APPLICATION_JSON).content(body), token(who))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/exams").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
    }

    @Test void createValidatesInput() throws Exception {
        String admin = token("admin@t.edu");
        List<String> bad = List.of(
                String.format(EXAM_JSON, subject1, "-5"), String.format(EXAM_JSON, subject1, "0"), String.format(EXAM_JSON, 99999, "100"),
                String.format(EXAM_JSON, subject1, "100").replace("2024-25", "2025"), String.format(EXAM_JSON, subject1, "100").replace("180", "0"),
                String.format(EXAM_JSON, subject1, "100").replace("End Semester Exam", "x"), String.format(EXAM_JSON, subject1, "100").replace("2025-04-25", "not-a-date"));
        for (String b : bad)
            mvc.perform(withToken(post("/api/v1/exams").contentType(MediaType.APPLICATION_JSON).content(b), admin)).andExpect(status().isUnprocessableEntity());
    }

    @Test void examPersistsAndIsListed() throws Exception {
        String admin = token("admin@t.edu");
        createExam(admin, subject1, "100");
        mvc.perform(withToken(get("/api/v1/exams"), admin)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("End Semester Exam")).andExpect(jsonPath("$.items[0].has_question_paper").value(false));
    }

    @Test void studentsCannotListExams() throws Exception {
        mvc.perform(withToken(get("/api/v1/exams"), token("stu@t.edu"))).andExpect(status().isForbidden());
    }

    @Test void facultySeesOnlyAssignedSubjects() throws Exception {
        int eid = createExam(token("admin@t.edu"), subject1, "100");
        mvc.perform(withToken(get("/api/v1/exams/" + eid), token("fac@t.edu"))).andExpect(status().isOk());
        String other = token("other@t.edu");
        mvc.perform(withToken(get("/api/v1/exams/" + eid), other)).andExpect(status().isNotFound());
        mvc.perform(withToken(get("/api/v1/exams"), other)).andExpect(jsonPath("$.total").value(0));
    }

    @Test void archivedExamsDisappearAndAreReadOnly() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "100");
        mvc.perform(withToken(post("/api/v1/exams/" + eid + "/archive"), admin)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("archived"));
        mvc.perform(withToken(get("/api/v1/exams"), admin)).andExpect(jsonPath("$.total").value(0));
        mvc.perform(withToken(patch("/api/v1/exams/" + eid).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Changed\"}"), admin)).andExpect(status().isConflict());
    }

    @Test void questionMarksCannotExceedTheExamMaximum() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "15");
        addQuestion(eid, admin, "Q1", "10", 201);
        mvc.perform(withToken(post("/api/v1/exams/" + eid + "/questions").contentType(MediaType.APPLICATION_JSON).content(String.format(Q, "Q2", "10")), admin))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("exceed")));
    }

    @Test void duplicateQuestionNumberAndBadFormatAreRejected() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "100");
        addQuestion(eid, admin, "Q1", "10", 201);
        addQuestion(eid, admin, "Q1", "10", 409);
        mvc.perform(withToken(post("/api/v1/exams/" + eid + "/questions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"number\":\"Q9\",\"text\":\"Explain polymorphism.\",\"max_marks\":5,\"answer_format\":\"telepathy\"}"), admin)).andExpect(status().isUnprocessableEntity());
    }

    @Test void unassignedFacultyCannotAddQuestions() throws Exception {
        int eid = createExam(token("admin@t.edu"), subject1, "100");
        addQuestion(eid, token("other@t.edu"), "Q1", "10", 404);
        addQuestion(eid, token("fac@t.edu"), "Q1", "10", 201);
    }

    @Test void readinessNeedsAnswerKeyRubricAndMatchingTotal() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "10");
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/readiness"), admin)).andExpect(jsonPath("$.ready").value(false));
        addQuestion(eid, admin, "Q1", "10", 201);
        Integer qid = com.jayway.jsonpath.JsonPath.read(mvc.perform(withToken(get("/api/v1/exams/" + eid), admin)).andReturn().getResponse().getContentAsString(), "$.questions[0].id");
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/readiness"), admin)).andExpect(jsonPath("$.issues[0]").value(org.hamcrest.Matchers.containsString("answer key")));
        mvc.perform(withToken(put("/api/v1/exams/" + eid + "/questions/" + qid + "/answer-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answer_text\":\"extends keyword\",\"concepts\":[\"extends\"]}"), admin)).andExpect(status().isOk());
        mvc.perform(withToken(put("/api/v1/exams/" + eid + "/questions/" + qid + "/rubric").contentType(MediaType.APPLICATION_JSON)
                .content("{\"criteria\":[{\"name\":\"definition\",\"marks\":5},{\"name\":\"example\",\"marks\":5}]}"), admin)).andExpect(status().isOk());
        mvc.perform(withToken(get("/api/v1/exams/" + eid + "/readiness"), admin)).andExpect(jsonPath("$.ready").value(true));
    }

    @Test void rubricTotalCannotExceedTheQuestionMaximum() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "100");
        addQuestion(eid, admin, "Q1", "10", 201);
        Integer qid = com.jayway.jsonpath.JsonPath.read(mvc.perform(withToken(get("/api/v1/exams/" + eid), admin)).andReturn().getResponse().getContentAsString(), "$.questions[0].id");
        mvc.perform(withToken(put("/api/v1/exams/" + eid + "/questions/" + qid + "/rubric").contentType(MediaType.APPLICATION_JSON)
                .content("{\"criteria\":[{\"name\":\"a\",\"marks\":8},{\"name\":\"b\",\"marks\":8}]}"), admin)).andExpect(status().isUnprocessableEntity());
    }

    @Test void examMaximumCannotDropBelowConfiguredQuestions() throws Exception {
        String admin = token("admin@t.edu");
        int eid = createExam(admin, subject1, "100");
        addQuestion(eid, admin, "Q1", "10", 201);
        mvc.perform(withToken(patch("/api/v1/exams/" + eid).contentType(MediaType.APPLICATION_JSON).content("{\"max_marks\":5}"), admin)).andExpect(status().isUnprocessableEntity());
    }

    @Test void duplicateCatalogEntriesConflict() throws Exception {
        String admin = token("admin@t.edu");
        mvc.perform(withToken(post("/api/v1/departments").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Computer Applications\"}"), admin)).andExpect(status().isConflict());
        mvc.perform(withToken(post("/api/v1/programs").contentType(MediaType.APPLICATION_JSON).content("{\"department_id\":99999,\"code\":\"X\",\"name\":\"X\"}"), admin)).andExpect(status().isConflict());
    }

    @Test void adminCreatesStudentWhoCanThenLogIn() throws Exception {
        String admin = token("admin@t.edu");
        String body = "{\"email\":\"new@t.edu\",\"full_name\":\"New Student\",\"role\":\"student\",\"password\":\"long-enough-pass\",\"enrollment_no\":\"BCA777\",\"program_id\":" + program + ",\"semester\":4}";
        mvc.perform(withToken(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(body), admin)).andExpect(status().isCreated());
        mvc.perform(withToken(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(body.replace("new@t.edu", "n2@t.edu")), admin)).andExpect(status().isConflict());
        mvc.perform(withToken(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(body.replace("new@t.edu", "n3@t.edu").replace(",\"enrollment_no\":\"BCA777\"", "")), admin))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"new@t.edu\",\"password\":\"long-enough-pass\"}")).andExpect(status().isOk());
    }
}
