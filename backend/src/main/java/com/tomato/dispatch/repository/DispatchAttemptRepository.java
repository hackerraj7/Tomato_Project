package com.tomato.dispatch.repository;

import com.tomato.dispatch.domain.DispatchAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DispatchAttemptRepository extends JpaRepository<DispatchAttempt, UUID> {

    List<DispatchAttempt> findByDispatchJobIdOrderByCreatedAtAsc(UUID dispatchJobId);
}
