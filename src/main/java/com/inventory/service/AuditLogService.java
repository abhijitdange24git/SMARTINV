package com.inventory.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

@Service
public class AuditLogService {
    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    public void logAction(String username, String action, String details) {
        // In a production system, this would write to an 'audit_logs' table
        log.info("AUDIT LOG | User: {} | Action: {} | Timestamp: {} | Details: {}",
                username, action, LocalDateTime.now(), details);
    }
}
