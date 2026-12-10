package com.promote.exam;

import com.promote.common.PageOut;
import com.promote.exam.ExamDtos.*;
import com.promote.security.AuthUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Admins and faculty only (class-level rule); creating/updating/archiving exams is further limited to admins. */
@RestController
@RequestMapping("/api/v1/exams")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class ExamController {
    private final ExamService service;

    public ExamController(ExamService service) { this.service = service; }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public ExamOut create(@Valid @RequestBody ExamIn in, @AuthenticationPrincipal AuthUser me) { return service.create(me, in); }

    @GetMapping
    public PageOut<ExamOut> list(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size,
                                 @RequestParam(required = false) String status, @RequestParam(name = "subject_id", required = false) Long subjectId,
                                 @AuthenticationPrincipal AuthUser me) {
        return service.list(me, page, size, status, subjectId);
    }

    @GetMapping("/{eid}")
    public ExamDetail read(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) { return service.detail(eid, me); }

    @PatchMapping("/{eid}") @PreAuthorize("hasRole('ADMIN')")
    public ExamOut update(@PathVariable("eid") Long eid, @Valid @RequestBody ExamPatch in, @AuthenticationPrincipal AuthUser me) { return service.update(eid, me, in); }

    @PostMapping("/{eid}/archive") @PreAuthorize("hasRole('ADMIN')")
    public ExamOut archive(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) { return service.archive(eid, me); }
    @PostMapping("/{eid}/restore") @PreAuthorize("hasRole('ADMIN')")
    public ExamOut restore(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) {
        return service.restore(eid, me);
    }

    @DeleteMapping("/{eid}") @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) {
        service.delete(eid, me);
    }

    @PostMapping("/{eid}/questions") @ResponseStatus(HttpStatus.CREATED)
    public QuestionOut addQuestion(@PathVariable("eid") Long eid, @Valid @RequestBody QuestionIn in, @AuthenticationPrincipal AuthUser me) {
        return service.addQuestion(eid, me, in);
    }

    @PutMapping("/{eid}/questions/{qid}/answer-key")
    public QuestionOut putKey(@PathVariable("eid") Long eid, @PathVariable("qid") Long qid, @Valid @RequestBody KeyIn in, @AuthenticationPrincipal AuthUser me) {
        return service.putKey(eid, qid, me, in);
    }

    @PutMapping("/{eid}/questions/{qid}/rubric")
    public QuestionOut putRubric(@PathVariable("eid") Long eid, @PathVariable("qid") Long qid, @Valid @RequestBody RubricIn in, @AuthenticationPrincipal AuthUser me) {
        return service.putRubric(eid, qid, me, in);
    }

    @GetMapping("/{eid}/readiness")
    public Readiness readiness(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) { return service.readiness(eid, me); }
}
