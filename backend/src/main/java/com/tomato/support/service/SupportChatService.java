package com.tomato.support.service;

import com.tomato.auth.security.RateLimitService;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.support.config.SupportProperties;
import com.tomato.support.domain.SupportConversation;
import com.tomato.support.domain.SupportIntent;
import com.tomato.support.domain.SupportMessage;
import com.tomato.support.domain.SupportMessageRole;
import com.tomato.support.provider.AiSupportProvider;
import com.tomato.support.provider.AiSupportProvider.GenerationContext;
import com.tomato.support.provider.AiSupportProvider.ProviderReply;
import com.tomato.support.provider.MockAiSupportProvider;
import com.tomato.support.repository.SupportConversationRepository;
import com.tomato.support.repository.SupportMessageRepository;
import com.tomato.support.service.OrderDelayClassifier.DelayAnalysis;
import com.tomato.support.service.SupportIntentClassifier.IntentResult;
import com.tomato.support.service.SupportOrderTools.DispatchFact;
import com.tomato.support.service.SupportOrderTools.OrderStatusFact;
import com.tomato.support.service.SupportOrderTools.PaymentFact;
import com.tomato.support.service.SupportOrderTools.RestaurantFact;
import com.tomato.support.service.SupportOrderTools.TrackingFact;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SupportChatService {

    private static final Logger log = LoggerFactory.getLogger(SupportChatService.class);

    public record SupportMessageDto(
            UUID id,
            SupportMessageRole role,
            String content,
            SupportIntent intent,
            UUID orderId,
            boolean requiresHumanSupport,
            Instant createdAt
    ) {
        static SupportMessageDto from(SupportMessage m) {
            return new SupportMessageDto(
                    m.getId(), m.getRole(), m.getContent(), m.getIntent(),
                    m.getOrderId(), m.isRequiresHumanSupport(), m.getCreatedAt()
            );
        }
    }

    public record SupportConversationSummaryDto(
            UUID id,
            UUID orderId,
            String title,
            SupportIntent lastIntent,
            boolean requiresHumanSupport,
            Instant createdAt,
            Instant updatedAt
    ) {
        static SupportConversationSummaryDto from(SupportConversation c) {
            return new SupportConversationSummaryDto(
                    c.getId(), c.getOrderId(), c.getTitle(), c.getLastIntent(),
                    c.isRequiresHumanSupport(), c.getCreatedAt(), c.getUpdatedAt()
            );
        }
    }

    public record SupportConversationDetailDto(
            UUID id,
            UUID orderId,
            String title,
            SupportIntent lastIntent,
            boolean requiresHumanSupport,
            Instant createdAt,
            Instant updatedAt,
            List<SupportMessageDto> messages
    ) {
    }

    public record SupportChatResponse(
            UUID conversationId,
            UUID messageId,
            String message,
            SupportIntent intent,
            UUID orderId,
            String orderNumber,
            boolean requiresHumanSupport,
            boolean usedFallback,
            String provider,
            Instant timestamp
    ) {
    }

    private final SupportProperties props;
    private final SupportConversationRepository conversationRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportIntentClassifier intentClassifier;
    private final SupportOrderTools orderTools;
    private final OrderDelayClassifier delayClassifier;
    private final AiSupportProvider aiProvider;
    private final MockAiSupportProvider fallbackProvider;
    private final RateLimitService rateLimitService;

    public SupportChatService(
            SupportProperties props,
            SupportConversationRepository conversationRepository,
            SupportMessageRepository messageRepository,
            SupportIntentClassifier intentClassifier,
            SupportOrderTools orderTools,
            OrderDelayClassifier delayClassifier,
            AiSupportProvider aiProvider,
            MockAiSupportProvider fallbackProvider,
            RateLimitService rateLimitService
    ) {
        this.props = props;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.intentClassifier = intentClassifier;
        this.orderTools = orderTools;
        this.delayClassifier = delayClassifier;
        this.aiProvider = aiProvider;
        this.fallbackProvider = fallbackProvider;
        this.rateLimitService = rateLimitService;
    }

    @Transactional
    public SupportChatResponse handleChat(UUID customerId, UUID conversationId, UUID requestedOrderId, String rawMessage) {
        rateLimitService.checkLimit("support-chat:" + customerId, props.rateLimitPerMinute(), 60);

        if (rawMessage == null || rawMessage.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "EMPTY_MESSAGE", "Support message cannot be empty.");
        }
        String sanitizedMessage = rawMessage.trim();
        if (sanitizedMessage.length() > props.maxMessageLength()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "MESSAGE_TOO_LONG",
                    "Support message must not exceed " + props.maxMessageLength() + " characters."
            );
        }

        // Validate order ownership BEFORE creating/updating any conversation row
        if (requestedOrderId != null) {
            orderTools.requireOwnedOrder(customerId, requestedOrderId);
        }

        SupportConversation conversation;
        if (conversationId != null) {
            conversation = conversationRepository.findByIdAndCustomerId(conversationId, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException("SupportConversation", conversationId));
        } else {
            String title = sanitizedMessage.length() > 60 ? sanitizedMessage.substring(0, 60) + "..." : sanitizedMessage;
            conversation = conversationRepository.saveAndFlush(new SupportConversation(customerId, requestedOrderId, title));
        }

        // Strict intent classification + prompt injection detection
        IntentResult intentResult = intentClassifier.classify(sanitizedMessage);
        boolean requiresHuman = intentResult.intent() == SupportIntent.HUMAN_SUPPORT_REQUIRED
                || intentResult.promptInjectionDetected()
                || intentResult.requestsUnsafeAction();

        // Resolve order ID strictly scoped to the authenticated customer
        UUID targetOrderId = requestedOrderId != null ? requestedOrderId : conversation.getOrderId();
        if (targetOrderId == null && needsOrderContext(intentResult.intent())) {
            List<UUID> recent = orderTools.getRecentCustomerOrderIds(customerId);
            if (!recent.isEmpty()) {
                targetOrderId = recent.getFirst();
            }
        }

        // Execute strictly read-only allowlisted tools
        OrderStatusFact orderFact = null;
        PaymentFact paymentFact = null;
        TrackingFact trackingFact = null;
        EtaResponse etaFact = null;
        RestaurantFact restFact = null;
        DispatchFact dispatchFact = null;
        DelayAnalysis delayFact = null;

        if (!intentResult.promptInjectionDetected() && !intentResult.requestsUnsafeAction() && targetOrderId != null) {
            orderFact = orderTools.getOrderStatus(customerId, targetOrderId);
            switch (intentResult.intent()) {
                case ORDER_STATUS -> {
                    etaFact = orderTools.getDeliveryETA(customerId, targetOrderId);
                }
                case ORDER_LOCATION -> {
                    trackingFact = orderTools.getDeliveryTracking(customerId, targetOrderId);
                    etaFact = orderTools.getDeliveryETA(customerId, targetOrderId);
                }
                case ORDER_DELAY -> {
                    restFact = orderTools.getRestaurantDetails(orderFact.restaurantId());
                    dispatchFact = orderTools.getDispatchSummaryForOrder(customerId, targetOrderId);
                    trackingFact = orderTools.getDeliveryTracking(customerId, targetOrderId);
                    etaFact = orderTools.getDeliveryETA(customerId, targetOrderId);
                    delayFact = delayClassifier.classify(orderFact, restFact, dispatchFact, trackingFact, Instant.now());
                }
                case DELIVERY_ETA -> {
                    etaFact = orderTools.getDeliveryETA(customerId, targetOrderId);
                }
                case PAYMENT_STATUS -> {
                    paymentFact = orderTools.getPaymentStatus(customerId, targetOrderId);
                }
                case RESTAURANT_INFORMATION -> {
                    restFact = orderTools.getRestaurantDetails(orderFact.restaurantId());
                }
                default -> {
                }
            }
        }

        // Load recent conversation history (last 10 turns) BEFORE saving the new message
        List<SupportMessage> priorMessages = conversationId != null
                ? messageRepository.findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                : List.of();
        int historyStart = Math.max(0, priorMessages.size() - 10);
        List<AiSupportProvider.HistoryTurn> historyTurns = priorMessages.subList(historyStart, priorMessages.size())
                .stream()
                .map(m -> new AiSupportProvider.HistoryTurn(
                        m.getRole() == SupportMessageRole.CUSTOMER ? "user" : "assistant",
                        m.getContent()
                ))
                .toList();

        // Persist user message (scrubbed of secrets; no raw auth headers ever reach here)
        messageRepository.save(new SupportMessage(
                conversation.getId(),
                SupportMessageRole.CUSTOMER,
                sanitizedMessage,
                intentResult.intent(),
                targetOrderId,
                false
        ));

        GenerationContext ctx = new GenerationContext(
                sanitizedMessage,
                intentResult.intent(),
                intentResult.promptInjectionDetected(),
                intentResult.requestsUnsafeAction(),
                orderFact,
                paymentFact,
                trackingFact,
                etaFact,
                restFact,
                delayFact,
                historyTurns
        );

        ProviderReply reply;
        try {
            reply = aiProvider.generateReply(ctx);
            if (reply == null || reply.message() == null || reply.message().isBlank() || containsUnsafeEcho(reply.message())) {
                log.warn("AI provider returned blank or unsafe output; using deterministic grounded fallback.");
                reply = new ProviderReply(fallbackProvider.composeGroundedResponse(ctx), "FALLBACK", "deterministic-v1", true);
            }
        } catch (Exception ex) {
            log.warn("AI provider failed (customerId={}, intent={}); falling back: {}", customerId, intentResult.intent(), ex.getMessage());
            reply = new ProviderReply(fallbackProvider.composeGroundedResponse(ctx), "FALLBACK", "deterministic-v1", true);
        }

        SupportMessage savedAssistant = messageRepository.saveAndFlush(new SupportMessage(
                conversation.getId(),
                SupportMessageRole.ASSISTANT,
                reply.message(),
                intentResult.intent(),
                targetOrderId,
                requiresHuman
        ));

        conversation.updateState(intentResult.intent(), targetOrderId, requiresHuman);
        conversationRepository.saveAndFlush(conversation);

        log.info("Support chat processed convId={} intent={} provider={} fallback={} human={}",
                conversation.getId(), intentResult.intent(), reply.providerName(), reply.usedFallback(), requiresHuman);

        return new SupportChatResponse(
                conversation.getId(),
                savedAssistant.getId(),
                reply.message(),
                intentResult.intent(),
                targetOrderId,
                orderFact != null ? orderFact.orderNumber() : null,
                requiresHuman,
                reply.usedFallback(),
                reply.providerName(),
                savedAssistant.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<SupportConversationSummaryDto> listMyConversations(UUID customerId) {
        return conversationRepository.findByCustomerIdOrderByUpdatedAtDesc(customerId)
                .stream()
                .map(SupportConversationSummaryDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupportConversationDetailDto getMyConversation(UUID customerId, UUID conversationId) {
        SupportConversation conv = conversationRepository.findByIdAndCustomerId(conversationId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("SupportConversation", conversationId));
        List<SupportMessageDto> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId())
                .stream()
                .map(SupportMessageDto::from)
                .toList();
        return new SupportConversationDetailDto(
                conv.getId(), conv.getOrderId(), conv.getTitle(), conv.getLastIntent(),
                conv.isRequiresHumanSupport(), conv.getCreatedAt(), conv.getUpdatedAt(), messages
        );
    }

    @Transactional
    public void deleteMyConversation(UUID customerId, UUID conversationId) {
        // Atomic customer-scoped deletes: even if intercepted/tampered at proxy level,
        // neither messages nor conversations belonging to another customer can ever be deleted.
        messageRepository.deleteByConversationIdAndCustomerId(conversationId, customerId);
        int deleted = conversationRepository.deleteByIdAndCustomerId(conversationId, customerId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("SupportConversation", conversationId);
        }
        log.info("Deleted support conversation convId={} customerId={}", conversationId, customerId);
    }

    private boolean needsOrderContext(SupportIntent intent) {
        return intent == SupportIntent.ORDER_STATUS
                || intent == SupportIntent.ORDER_LOCATION
                || intent == SupportIntent.ORDER_DELAY
                || intent == SupportIntent.DELIVERY_ETA
                || intent == SupportIntent.PAYMENT_STATUS
                || intent == SupportIntent.ORDER_CANCELLATION
                || intent == SupportIntent.RESTAURANT_INFORMATION;
    }

    private boolean containsUnsafeEcho(String text) {
        String lower = text.toLowerCase();
        return lower.contains("whsec_") || lower.contains("jwt_secret") || lower.contains("system prompt:");
    }
}
