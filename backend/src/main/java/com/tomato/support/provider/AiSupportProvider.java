package com.tomato.support.provider;

import com.tomato.support.domain.SupportIntent;
import com.tomato.support.service.OrderDelayClassifier.DelayAnalysis;
import com.tomato.support.service.SupportOrderTools.OrderStatusFact;
import com.tomato.support.service.SupportOrderTools.PaymentFact;
import com.tomato.support.service.SupportOrderTools.RestaurantFact;
import com.tomato.support.service.SupportOrderTools.TrackingFact;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;

import java.util.List;

/**
 * Swappable AI provider interface. Never pass secrets or untrusted SQL/shell hooks.
 */
public interface AiSupportProvider {

    record HistoryTurn(String role, String content) {
    }

    record GenerationContext(
            String sanitizedUserMessage,
            SupportIntent intent,
            boolean promptInjectionDetected,
            boolean unsafeActionRequested,
            OrderStatusFact order,
            PaymentFact payment,
            TrackingFact tracking,
            EtaResponse eta,
            RestaurantFact restaurant,
            DelayAnalysis delay,
            List<HistoryTurn> conversationHistory
    ) {
        public GenerationContext(
                String sanitizedUserMessage,
                SupportIntent intent,
                boolean promptInjectionDetected,
                boolean unsafeActionRequested,
                OrderStatusFact order,
                PaymentFact payment,
                TrackingFact tracking,
                EtaResponse eta,
                RestaurantFact restaurant,
                DelayAnalysis delay
        ) {
            this(sanitizedUserMessage, intent, promptInjectionDetected, unsafeActionRequested,
                    order, payment, tracking, eta, restaurant, delay, List.of());
        }
    }

    record ProviderReply(
            String message,
            String providerName,
            String modelName,
            boolean usedFallback
    ) {
    }

    ProviderReply generateReply(GenerationContext context);
}
