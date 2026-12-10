package com.promote.results;

import com.promote.security.AuthUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/results")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class ResultController {

    private final ResultService service;

    public ResultController(ResultService service) {
        this.service = service;
    }

    @PostMapping("/submissions/{submissionId}/publish")
    public ResultService.PublishOut publish(
            @PathVariable Long submissionId,
            @AuthenticationPrincipal AuthUser user) {
        return service.publish(submissionId, user);
    }

    @GetMapping
    public java.util.List<ResultService.ResultRow> list(
            @AuthenticationPrincipal AuthUser user) {
        return service.list(user);
    }
}