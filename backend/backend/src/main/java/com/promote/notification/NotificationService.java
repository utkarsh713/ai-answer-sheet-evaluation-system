package com.promote.notification;

import com.promote.common.ApiException;
import com.promote.domain.Notification;
import com.promote.repo.NotificationRepository;
import com.promote.security.AuthUser;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotificationService {

    public record NotificationOut(
            Long id,
            String message,
            boolean read,
            LocalDateTime createdAt
    ) {}

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<NotificationOut> list(AuthUser user) {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.id())
                .stream()
                .map(this::toOut)
                .toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(AuthUser user) {
        return notifications.countByUserIdAndReadFalse(user.id());
    }

    public NotificationOut markRead(Long notificationId, AuthUser user) {
        Notification notification = notifications.findById(notificationId)
                .orElseThrow(() -> ApiException.notFound("Notification"));

        if (!notification.getUserId().equals(user.id())) {
            throw ApiException.notFound("Notification");
        }

        notification.setRead(true);
        return toOut(notifications.save(notification));
    }

    public long markAllRead(AuthUser user) {
        List<Notification> unread =
                notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(user.id());

        unread.forEach(notification -> notification.setRead(true));
        notifications.saveAll(unread);

        return unread.size();
    }

    private NotificationOut toOut(Notification notification) {
        return new NotificationOut(
                notification.getId(),
                notification.getMessage(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}