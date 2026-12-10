package com.promote.notification;

import com.promote.security.AuthUser;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotificationService.NotificationOut> list(
            @AuthenticationPrincipal AuthUser user) {
        return service.list(user);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(
            @AuthenticationPrincipal AuthUser user) {
        return Map.of("count", service.unreadCount(user));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationService.NotificationOut markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal AuthUser user) {
        return service.markRead(notificationId, user);
    }

    @PostMapping("/read-all")
    public Map<String, Long> markAllRead(
            @AuthenticationPrincipal AuthUser user) {
        return Map.of("updated", service.markAllRead(user));
    }
}