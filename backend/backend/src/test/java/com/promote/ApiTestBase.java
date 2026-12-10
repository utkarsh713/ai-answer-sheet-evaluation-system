package com.promote;

import com.jayway.jsonpath.JsonPath;
import com.promote.domain.*;
import com.promote.repo.*;
import com.promote.security.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Shared setup: a department/program/two subjects, an admin, two faculty (one per subject) and one student. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class ApiTestBase {
    protected static final String PW = "correct-horse-battery";
    @Autowired protected MockMvc mvc;
    @Autowired protected UserRepository users;
    @Autowired protected DepartmentRepository departments;
    @Autowired protected ProgramRepository programs;
    @Autowired protected SubjectRepository subjects;
    @Autowired protected FacultyAssignmentRepository assignments;
    @Autowired protected StudentProfileRepository students;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected LoginRateLimiter limiter;
    protected Long subject1, subject2, program;

    @BeforeEach
    void world() {
        limiter.reset();
        Department d = new Department(); d.setName("Computer Applications"); departments.saveAndFlush(d);
        Program p = new Program(); p.setDepartmentId(d.getId()); p.setCode("BCA"); p.setName("BCA"); programs.saveAndFlush(p);
        program = p.getId();
        subject1 = subject(p.getId(), "BCA401", "Java");
        subject2 = subject(p.getId(), "BCA402", "DBMS");
        user("admin@t.edu", "admin");
        assignments.saveAndFlush(assign(user("fac@t.edu", "faculty"), subject1));
        assignments.saveAndFlush(assign(user("other@t.edu", "faculty"), subject2));
        student("stu@t.edu", "BCA003");
    }

    protected Long subject(Long programId, String code, String name) {
        Subject s = new Subject(); s.setProgramId(programId); s.setSemester(4); s.setCode(code); s.setName(name);
        return subjects.saveAndFlush(s).getId();
    }

    protected Long user(String email, String role) {
        User u = new User(); u.setEmail(email); u.setFullName(email.split("@")[0]); u.setRole(role); u.setPasswordHash(encoder.encode(PW));
        return users.saveAndFlush(u).getId();
    }

    protected FacultyAssignment assign(Long userId, Long subjectId) {
        FacultyAssignment a = new FacultyAssignment(); a.setUserId(userId); a.setSubjectId(subjectId); return a;
    }

    protected void student(String email, String enrollment) {
        Long uid = user(email, "student");
        StudentProfile sp = new StudentProfile(); sp.setUserId(uid); sp.setEnrollmentNo(enrollment); sp.setProgramId(program); sp.setSemester(4);
        students.saveAndFlush(sp);
    }

    protected String token(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PW + "\"}")).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.access_token");
    }

    protected MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder b, String token) {
        return token == null ? b : b.header("Authorization", "Bearer " + token);
    }

    protected static final String EXAM_JSON = "{\"title\":\"End Semester Exam\",\"session\":\"2024-25\",\"subject_id\":%d,\"exam_date\":\"2025-04-25\",\"max_marks\":%s,\"duration_minutes\":180}";

    protected int createExam(String adminToken, Long subjectId, String maxMarks) throws Exception {
        String body = mvc.perform(withToken(post("/api/v1/exams").contentType(MediaType.APPLICATION_JSON).content(String.format(EXAM_JSON, subjectId, maxMarks)), adminToken))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
