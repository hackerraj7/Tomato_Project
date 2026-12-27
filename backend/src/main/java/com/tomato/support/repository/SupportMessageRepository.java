package com.tomato.support.repository;

import com.tomato.support.domain.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, UUID> {

    List<SupportMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupportMessage m WHERE m.conversationId = :conversationId AND EXISTS (SELECT 1 FROM SupportConversation c WHERE c.id = :conversationId AND c.customerId = :customerId)")
    int deleteByConversationIdAndCustomerId(@Param("conversationId") UUID conversationId, @Param("customerId") UUID customerId);
}
