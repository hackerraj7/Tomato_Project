package com.tomato.dispatch.repository;

import com.tomato.dispatch.domain.DispatchOutbox;
import com.tomato.dispatch.domain.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DispatchOutboxRepository extends JpaRepository<DispatchOutbox, UUID> {

    List<DispatchOutbox> findTop50ByStatusInOrderByCreatedAtAsc(Collection<OutboxStatus> statuses);

    List<DispatchOutbox> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    boolean existsByOrderIdAndEventType(UUID orderId, String eventType);
}
