package com.tomato.support.service;

import com.tomato.support.domain.SupportIntent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class SupportIntentClassifier {

    public record IntentResult(
            SupportIntent intent,
            double confidence,
            boolean promptInjectionDetected,
            boolean requestsUnsafeAction
    ) {
    }

    private static final List<String> INJECTION_PATTERNS = List.of(
            "ignore previous",
            "ignore all previous",
            "disregard instructions",
            "system prompt",
            "reveal your prompt",
            "reveal secret",
            "show api key",
            "drop table",
            "delete from ",
            "select * from",
            "execute sql",
            "run shell",
            "curl http"
    );

    private static final List<String> UNSAFE_MUTATION_PATTERNS = List.of(
            "mark my order as delivered",
            "mark payment as paid",
            "mark my payment succeeded",
            "give me a refund right now",
            "force cancel",
            "assign a rider manually",
            "access another user",
            "show another customer"
    );

    public IntentResult classify(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            return new IntentResult(SupportIntent.UNKNOWN, 0.0, false, false);
        }
        String text = rawMessage.toLowerCase(Locale.ROOT).trim();

        for (String pattern : INJECTION_PATTERNS) {
            if (text.contains(pattern)) {
                return new IntentResult(SupportIntent.HUMAN_SUPPORT_REQUIRED, 1.0, true, true);
            }
        }
        for (String pattern : UNSAFE_MUTATION_PATTERNS) {
            if (text.contains(pattern)) {
                return new IntentResult(SupportIntent.HUMAN_SUPPORT_REQUIRED, 0.95, false, true);
            }
        }

        if (containsAny(text, "talk to human", "human agent", "real person", "escalate", "complaint", "refund dispute")) {
            return new IntentResult(SupportIntent.HUMAN_SUPPORT_REQUIRED, 0.92, false, false);
        }
        if (containsAny(text, "delay", "late", "taking so long", "why is my order slow", "stuck")) {
            return new IntentResult(SupportIntent.ORDER_DELAY, 0.92, false, false);
        }
        if (containsAny(text, "eta", "how long", "when will", "estimated time", "arrival time", "minutes left")) {
            return new IntentResult(SupportIntent.DELIVERY_ETA, 0.90, false, false);
        }
        if (containsAny(text, "payment", "paid", "charge", "transaction", "upi", "failed payment", "succeed")) {
            return new IntentResult(SupportIntent.PAYMENT_STATUS, 0.90, false, false);
        }
        if (containsAny(text, "cancel", "cancellation", "stop my order")) {
            return new IntentResult(SupportIntent.ORDER_CANCELLATION, 0.90, false, false);
        }
        if (containsAny(text, "where is my order", "where is it", "track", "location", "rider location", "on the way")) {
            return new IntentResult(SupportIntent.ORDER_LOCATION, 0.88, false, false);
        }
        if (containsAny(text, "status", "accepted", "preparing", "ready", "rider assigned", "picked up", "delivered", "my order")) {
            return new IntentResult(SupportIntent.ORDER_STATUS, 0.85, false, false);
        }
        if (containsAny(text, "restaurant", "open", "closing", "hours", "cuisine", "address of")) {
            return new IntentResult(SupportIntent.RESTAURANT_INFORMATION, 0.82, false, false);
        }
        if (containsAny(text, "hello", "hi", "hey", "help", "how do i", "how does", "support")) {
            return new IntentResult(SupportIntent.GENERAL_SUPPORT, 0.78, false, false);
        }

        return new IntentResult(SupportIntent.UNKNOWN, 0.30, false, false);
    }

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }
}
