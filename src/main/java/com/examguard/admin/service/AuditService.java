package com.examguard.admin.service;

import com.examguard.admin.domain.AuditLog;
import com.examguard.admin.repo.AuditLogRepository;
import com.examguard.common.security.AppUserDetails;
import java.time.Instant;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final int MAX_DETAIL_LEN = 1000;

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(String action, String targetType, String targetId, String detail) {
        recordAs(currentActor(), action, targetType, targetId, detail);
    }

    @Transactional
    public void recordAs(String actor, String action, String targetType, String targetId, String detail) {
        String safeActor = (actor == null || actor.isBlank()) ? "system" : actor;
        String safeDetail = detail;
        if (safeDetail != null && safeDetail.length() > MAX_DETAIL_LEN) {
            safeDetail = safeDetail.substring(0, MAX_DETAIL_LEN);
        }
        auditLogRepository.save(new AuditLog(
            Instant.now(),
            safeActor,
            action,
            targetType,
            targetId,
            safeDetail
        ));
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AppUserDetails details) {
            return details.getUsername();
        }
        if (auth != null && auth.isAuthenticated() && auth.getName() != null) {
            return auth.getName();
        }
        return "system";
    }
}
