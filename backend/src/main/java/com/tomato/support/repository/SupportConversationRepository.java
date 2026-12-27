package com.tomato.support.repository;

import com.tomato.support.domain.SupportConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportConversationRepository extends JpaRepository<SupportConversation, UUID> {

    List<SupportConversation> findByCustomerIdOrderByUpdatedAtDesc(UUID customerId);

    Optional<SupportConversation> findByIdAndCustomerId(UUID id, UUID customerId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupportConversation c WHERE c.id = :id AND c.customerId = :customerId")
    int deleteByIdAndCustomerId(@Param("id") UUID id, @Param("customerId") UUID customerId);
}
