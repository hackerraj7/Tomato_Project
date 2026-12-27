package com.tomato.admin.service;

import com.tomato.admin.domain.AdminAuditLog;
import com.tomato.admin.repository.AdminAuditLogRepository;
import com.tomato.common.api.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AdminAuditService {

    public record AuditLogDto(
            UUID id,
            UUID actorAdminId,
            String actionType,
            String targetEntity,
            UUID targetId,
            String reason,
            Instant createdAt
    ) {
        static AuditLogDto from(AdminAuditLog a) {
            return new AuditLogDto(
                    a.getId(), a.getActorAdminId(), a.getActionType(),
                    a.getTargetEntity(), a.getTargetId(), a.getReason(), a.getCreatedAt()
            );
        }
    }

    private final AdminAuditLogRepository repository;

    public AdminAuditService(AdminAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID actorAdminId, String actionType, String targetEntity, UUID targetId, String reason) {
        if (actorAdminId == null) return;
        repository.saveAndFlush(new AdminAuditLog(actorAdminId, actionType, targetEntity, targetId, reason));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> listLogs(int page, int size) {
        return PageResponse.from(
                repository.findAllByOrderByCreatedAtDesc(
                        PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)))
                ).map(AuditLogDto::from)
        );
    }
}
