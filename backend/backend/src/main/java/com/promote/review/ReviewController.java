package com.promote.review;

import com.promote.security.AuthUser;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reviews")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @GetMapping("/queue")
    public List<ReviewService.ReviewItem> queue(
            @AuthenticationPrincipal AuthUser user) {
        return service.queue(user);
    }

    @GetMapping("/submissions/{submissionId}")
    public java.util.Map<String, Object> submissionDetail(
            @PathVariable Long submissionId,
            @AuthenticationPrincipal AuthUser user) {
        return service.submissionDetail(submissionId, user);
    }

    @PostMapping("/evaluations/{evaluationId}")
    public ReviewService.ReviewOut submit(
            @PathVariable Long evaluationId,
            @RequestBody ReviewService.ReviewIn body,
            @AuthenticationPrincipal AuthUser user) {
        return service.submit(evaluationId, body, user);
    }
}
