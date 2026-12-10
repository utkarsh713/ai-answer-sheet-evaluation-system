package com.promote.catalog;

import com.promote.domain.*;
import com.promote.repo.*;
import com.promote.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    public record DepartmentIn(@NotBlank @Size(min = 2, max = 150) String name) { }
    public record ProgramIn(@NotNull Long departmentId, @NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 150) String name,
                            @Min(1) @Max(16) Integer semesters) { }
    public record SubjectIn(@NotNull Long programId, @NotNull @Min(1) @Max(16) Integer semester, @NotBlank @Size(max = 30) String code,
                            @NotBlank @Size(max = 150) String name) { }
    public record UserIn(@NotBlank @Email String email, @NotBlank @Size(min = 2, max = 150) String fullName,
                         @NotBlank @Pattern(regexp = "(?i)admin|faculty|student") String role, @NotBlank @Size(min = 10, max = 72) String password,
                         String enrollmentNo, Long programId, Integer semester, List<Long> subjectIds) { }
    public record UserRow(Long id, String email, String fullName, String role, boolean active, LocalDateTime createdAt, String enrollmentNo) {
        static UserRow of(User u, StudentProfileRepository students) {
            String enrollment = students.findByUserId(u.getId()).map(StudentProfile::getEnrollmentNo).orElse(null);
            return new UserRow(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.isActive(), u.getCreatedAt(), enrollment);
        }
    }
    public record DepartmentOut(Long id, String name) { }
    public record ProgramOut(Long id, Long departmentId, String code, String name, int semesters) { }
    public record SubjectOut(Long id, Long programId, int semester, String code, String name) { }
    public record AssignmentIn(@NotNull List<Long> subjectIds) { }


    private final CatalogService service;
    private final DepartmentRepository departments;
    private final ProgramRepository programs;
    private final UserRepository users;
    private final StudentProfileRepository students;

    public CatalogController(CatalogService service, DepartmentRepository departments, ProgramRepository programs, UserRepository users, StudentProfileRepository students) {
        this.service = service; this.departments = departments; this.programs = programs; this.users = users; this.students = students;
    }

    @PostMapping("/departments") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public DepartmentOut addDepartment(@Valid @RequestBody DepartmentIn in) {
        Department d = service.addDepartment(in.name());
        return new DepartmentOut(d.getId(), d.getName());
    }

    @GetMapping("/departments")
    public List<DepartmentOut> departments() {
        return departments.findAll().stream().map(d -> new DepartmentOut(d.getId(), d.getName())).sorted((a, b) -> a.name().compareToIgnoreCase(b.name())).toList();
    }

    @PostMapping("/programs") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public ProgramOut addProgram(@Valid @RequestBody ProgramIn in) {
        Program p = service.addProgram(in.departmentId(), in.code(), in.name(), in.semesters() == null ? 8 : in.semesters());
        return new ProgramOut(p.getId(), p.getDepartmentId(), p.getCode(), p.getName(), p.getSemesters());
    }

    @GetMapping("/programs")
    public List<ProgramOut> programs() {
        return programs.findAll().stream().map(p -> new ProgramOut(p.getId(), p.getDepartmentId(), p.getCode(), p.getName(), p.getSemesters())).toList();
    }

    @PostMapping("/subjects") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public SubjectOut addSubject(@Valid @RequestBody SubjectIn in) {
        Subject s = service.addSubject(in.programId(), in.semester(), in.code(), in.name());
        return new SubjectOut(s.getId(), s.getProgramId(), s.getSemester(), s.getCode(), s.getName());
    }

    @GetMapping("/subjects")
    public List<SubjectOut> subjects(@RequestParam(name = "program_id", required = false) Long programId) {
        return service.listSubjects(programId).stream().map(s -> new SubjectOut(s.getId(), s.getProgramId(), s.getSemester(), s.getCode(), s.getName())).toList();
    }

    @PostMapping("/users") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public UserRow addUser(@Valid @RequestBody UserIn in, @AuthenticationPrincipal AuthUser admin) {
        return UserRow.of(service.addUser(admin, in), students);
    }

    @GetMapping("/users") @PreAuthorize("hasRole('ADMIN')")
    public List<UserRow> users(@RequestParam(required = false) String role, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "50") int size) {
        int s = Math.min(Math.max(size, 1), 200);
        return users.findAll(PageRequest.of(Math.max(page, 1) - 1, s)).stream()
                .filter(u -> role == null || role.equalsIgnoreCase(u.getRole())).map(u -> UserRow.of(u, students)).toList();
    }

    @GetMapping("/users/{userId}/assignments")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Long> facultyAssignments(@PathVariable Long userId) {
        User faculty = users.findById(userId)
                .orElseThrow(() -> com.promote.common.ApiException.notFound("Faculty"));
        if (!"faculty".equalsIgnoreCase(faculty.getRole())) {
            throw com.promote.common.ApiException.unprocessable("Assignments can only be viewed for faculty accounts");
        }
        return service.listFacultyAssignments(userId);
    }

    @PutMapping("/users/{userId}/assignments")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Long> updateFacultyAssignments(
            @PathVariable Long userId,
            @Valid @RequestBody AssignmentIn in,
            @AuthenticationPrincipal AuthUser admin) {
        return service.updateFacultyAssignments(admin, userId, in.subjectIds());
    }
}
