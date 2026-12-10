package com.promote.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.promote.domain.AuditLog;
import com.promote.repo.AuditLogRepository;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes audit rows in their own transaction so a failed login is still recorded when the request is rolled back. */
@Service
public class AuditService {
    private final AuditLogRepository repo;
    private final ObjectMapper json;

    public AuditService(AuditLogRepository repo, ObjectMapper json) {
        this.repo = repo;
        this.json = json;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(Long userId, String action, String entity, Long entityId, Map<String, ?> detail) {
        AuditLog a = new AuditLog();
        a.setUserId(userId);
        a.setAction(action);
        a.setEntity(entity);
        a.setEntityId(entityId);
        try {
            a.setDetail(json.writeValueAsString(detail == null ? Map.of() : detail));
        } catch (JsonProcessingException e) {
            a.setDetail("{}");
        }
        repo.save(a);
    }
}
