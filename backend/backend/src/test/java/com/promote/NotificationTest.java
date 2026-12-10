package com.promote;

import com.promote.domain.Notification;
import com.promote.repo.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotificationTest extends ApiTestBase {

    @Autowired
    NotificationRepository notifications;

    private Long addNotification(String email, String message) {
        Notification n = new Notification();
        n.setUserId(users.findByEmailIgnoreCase(email).orElseThrow().getId());
        n.setMessage(message);
        return notifications.saveAndFlush(n).getId();
    }

    @Test
    void userSeesOnlyOwnNotifications() throws Exception {
        addNotification("stu@t.edu", "Your result is published");
        addNotification("admin@t.edu", "New answer sheets uploaded");

        mvc.perform(withToken(
                get("/api/v1/notifications"),
                token("stu@t.edu")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].message").value("Your result is published"));
    }

    @Test
    void unreadCountIsScopedToCurrentUser() throws Exception {
        addNotification("stu@t.edu", "Notification one");
        addNotification("stu@t.edu", "Notification two");
        addNotification("admin@t.edu", "Admin notification");

        mvc.perform(withToken(
                get("/api/v1/notifications/unread-count"),
                token("stu@t.edu")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void userCanMarkOwnNotificationRead() throws Exception {
        Long id = addNotification("stu@t.edu", "Result published");

        mvc.perform(withToken(
                patch("/api/v1/notifications/" + id + "/read"),
                token("stu@t.edu")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        assertTrue(notifications.findById(id).orElseThrow().isRead());
    }

    @Test
    void userCannotReadAnotherUsersNotification() throws Exception {
        Long id = addNotification("admin@t.edu", "Private admin notification");

        mvc.perform(withToken(
                patch("/api/v1/notifications/" + id + "/read"),
                token("stu@t.edu")))
                .andExpect(status().isNotFound());

        assertFalse(notifications.findById(id).orElseThrow().isRead());
    }

    @Test
    void markAllReadOnlyUpdatesCurrentUsersNotifications() throws Exception {
        Long studentNotification = addNotification("stu@t.edu", "Student notification");
        Long adminNotification = addNotification("admin@t.edu", "Admin notification");

        mvc.perform(withToken(
                post("/api/v1/notifications/read-all"),
                token("stu@t.edu")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1));

        assertTrue(notifications.findById(studentNotification).orElseThrow().isRead());
        assertFalse(notifications.findById(adminNotification).orElseThrow().isRead());
    }

    @Test
    void notificationEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/notifications/unread-count"))
                .andExpect(status().isUnauthorized());
    }
}