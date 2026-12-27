package com.tomato.support.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.support.service.SupportChatService;
import com.tomato.support.service.SupportChatService.SupportChatResponse;
import com.tomato.support.service.SupportChatService.SupportConversationDetailDto;
import com.tomato.support.service.SupportChatService.SupportConversationSummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/support")
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "AI Customer Support", description = "Grounded, read-only AI support assistant for customer orders, delays, ETA, and payments")
public class SupportController {

    public record ChatRequest(
            @NotBlank(message = "Message is required")
            @Size(max = 1000, message = "Message must not exceed 1000 characters")
            String message,
            UUID conversationId,
            UUID orderId
    ) {
    }

    public record FollowUpMessageRequest(
            @NotBlank(message = "Message is required")
            @Size(max = 1000, message = "Message must not exceed 1000 characters")
            String message,
            UUID orderId
    ) {
    }

    private final SupportChatService supportChatService;

    public SupportController(SupportChatService supportChatService) {
        this.supportChatService = supportChatService;
    }

    @PostMapping({"/chat", "/ask"})
    @Operation(
            summary = "Send a message to the AI customer support assistant (alias: /api/support/ask)",
            description = "Classifies intent, guards against prompt injection, invokes strictly read-only allowlisted order tools, and returns a grounded response."
    )
    public ResponseEntity<ApiResponse<SupportChatResponse>> chat(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChatRequest request
    ) {
        SupportChatResponse reply = supportChatService.handleChat(
                user.getId(),
                request.conversationId(),
                request.orderId(),
                request.message()
        );
        return ResponseEntity.ok(ApiResponse.ok(reply, "Support response generated"));
    }

    @GetMapping("/conversations")
    @Operation(summary = "List support conversations belonging to the authenticated customer")
    public ResponseEntity<ApiResponse<List<SupportConversationSummaryDto>>> listConversations(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supportChatService.listMyConversations(user.getId())));
    }

    @GetMapping("/conversations/{conversationId}")
    @Operation(summary = "Get a single customer support conversation and its messages")
    public ResponseEntity<ApiResponse<SupportConversationDetailDto>> getConversation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID conversationId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supportChatService.getMyConversation(user.getId(), conversationId)));
    }

    @PostMapping("/conversations/{conversationId}/messages")
    @Operation(summary = "Append a follow-up message to an existing customer support conversation")
    public ResponseEntity<ApiResponse<SupportChatResponse>> addMessage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID conversationId,
            @Valid @RequestBody FollowUpMessageRequest request
    ) {
        SupportChatResponse reply = supportChatService.handleChat(
                user.getId(),
                conversationId,
                request.orderId(),
                request.message()
        );
        return ResponseEntity.ok(ApiResponse.ok(reply, "Support response generated"));
    }

    @DeleteMapping("/conversations/{conversationId}")
    @Operation(summary = "Permanently delete a customer support conversation and its messages")
    public ResponseEntity<ApiResponse<Void>> deleteConversation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID conversationId
    ) {
        supportChatService.deleteMyConversation(user.getId(), conversationId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Conversation deleted"));
    }
}
