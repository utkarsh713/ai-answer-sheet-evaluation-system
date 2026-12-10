package com.promote.catalog;

import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.domain.*;
import com.promote.repo.*;
import com.promote.security.AuthUser;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {
    private final DepartmentRepository departments;
    private final ProgramRepository programs;
    private final SubjectRepository subjects;
    private final UserRepository users;
    private final StudentProfileRepository students;
    private final FacultyAssignmentRepository assignments;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public CatalogService(DepartmentRepository departments, ProgramRepository programs, SubjectRepository subjects, UserRepository users,
                          StudentProfileRepository students, FacultyAssignmentRepository assignments, PasswordEncoder encoder, AuditService audit) {
        this.departments = departments; this.programs = programs; this.subjects = subjects; this.users = users;
        this.students = students; this.assignments = assignments; this.encoder = encoder; this.audit = audit;
    }

    public Department addDepartment(String name) {
        Department d = new Department();
        d.setName(name.trim());
        try { return departments.saveAndFlush(d); }
        catch (DataIntegrityViolationException e) { throw ApiException.conflict("Department already exists"); }
    }

    public Program addProgram(Long departmentId, String code, String name, int semesters) {
        Program p = new Program();
        p.setDepartmentId(departmentId); p.setCode(code.trim()); p.setName(name.trim()); p.setSemesters(semesters);
        try { return programs.saveAndFlush(p); }
        catch (DataIntegrityViolationException e) { throw ApiException.conflict("Program code exists in this department or department not found"); }
    }

    public Subject addSubject(Long programId, int semester, String code, String name) {
        Subject s = new Subject();
        s.setProgramId(programId); s.setSemester(semester); s.setCode(code.trim()); s.setName(name.trim());
        try { return subjects.saveAndFlush(s); }
        catch (DataIntegrityViolationException e) { throw ApiException.conflict("Subject code exists in this program or program not found"); }
    }

    public List<Subject> listSubjects(Long programId) {
        return programId == null ? subjects.findAll() : subjects.findByProgramIdOrderByCode(programId);
    }

    @Transactional
    public User addUser(AuthUser admin, CatalogController.UserIn in) {
        String role = in.role().toLowerCase();
        if (role.equals("student") && (in.enrollmentNo() == null || in.enrollmentNo().isBlank() || in.programId() == null || in.semester() == null)) {
            throw ApiException.unprocessable("Students need enrollment_no, program_id and semester");
        }

        String normalizedEmail = in.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("Email already exists");
        }

        if (role.equals("student") && students.existsByEnrollmentNo(in.enrollmentNo().trim())) {
            throw ApiException.conflict("Enrollment number already exists");
        }

        User u = new User();
        u.setEmail(normalizedEmail); u.setFullName(in.fullName().trim()); u.setRole(role);
        u.setPasswordHash(encoder.encode(in.password()));
        try {
            users.saveAndFlush(u);
            if (role.equals("student")) {
                StudentProfile sp = new StudentProfile();
                sp.setUserId(u.getId()); sp.setEnrollmentNo(in.enrollmentNo().trim()); sp.setProgramId(in.programId()); sp.setSemester(in.semester());
                students.saveAndFlush(sp);
            }
            if (role.equals("faculty") && in.subjectIds() != null) {
                for (Long sid : in.subjectIds()) {
                    FacultyAssignment fa = new FacultyAssignment();
                    fa.setUserId(u.getId()); fa.setSubjectId(sid);
                    assignments.saveAndFlush(fa);
                }
            }
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Email or enrollment number already exists, or a reference is invalid");
        }
        audit.log(admin.id(), "user.create", "user", u.getId(), Map.of("role", role));
        return u;
    }

    public List<Long> listFacultyAssignments(Long userId) {
        return assignments.findByUserId(userId).stream()
                .map(FacultyAssignment::getSubjectId)
                .sorted()
                .toList();
    }

    @Transactional
    public List<Long> updateFacultyAssignments(AuthUser admin, Long userId, List<Long> subjectIds) {
        User faculty = users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Faculty"));

        if (!"faculty".equalsIgnoreCase(faculty.getRole())) {
            throw ApiException.unprocessable("Assignments can only be managed for faculty accounts");
        }

        if (subjectIds == null || subjectIds.stream().anyMatch(id -> id == null)) {
            throw ApiException.unprocessable("A valid subject list is required");
        }

        java.util.Set<Long> desired = new java.util.HashSet<>(subjectIds);
        if (desired.size() != subjectIds.size()) {
            throw ApiException.unprocessable("Duplicate subject IDs are not allowed");
        }

        if (subjects.findAllById(desired).size() != desired.size()) {
            throw ApiException.unprocessable("One or more subjects do not exist");
        }

        List<FacultyAssignment> current = assignments.findByUserId(userId);
        java.util.Set<Long> existing = current.stream()
                .map(FacultyAssignment::getSubjectId)
                .collect(java.util.stream.Collectors.toSet());

        for (FacultyAssignment assignment : current) {
            if (!desired.contains(assignment.getSubjectId())) {
                assignments.delete(assignment);
            }
        }

        for (Long subjectId : desired) {
            if (!existing.contains(subjectId)) {
                FacultyAssignment assignment = new FacultyAssignment();
                assignment.setUserId(userId);
                assignment.setSubjectId(subjectId);
                assignments.save(assignment);
            }
        }

        List<Long> result = desired.stream().sorted().toList();
        audit.log(admin.id(), "faculty.assignments.update", "user", userId,
                Map.of("subject_ids", result));
        return result;
    }
}
