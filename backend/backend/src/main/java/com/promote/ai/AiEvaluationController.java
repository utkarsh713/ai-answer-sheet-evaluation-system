package com.promote.ai;

import com.promote.security.AuthUser;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class AiEvaluationController {
    private final AiEvaluationService service;
    public AiEvaluationController(AiEvaluationService service) { this.service = service; }

    public record EvaluateIn(String language) { }

    @PostMapping("/exams/{examId}/submissions/{submissionId}/evaluate")
    public Map<String, Object> evaluate(@PathVariable Long examId, @PathVariable Long submissionId,
            @RequestBody(required = false) EvaluateIn in, @AuthenticationPrincipal AuthUser me) {
        return service.evaluate(examId, submissionId, in == null || in.language() == null ? "eng" : in.language(), me);
    }
}
