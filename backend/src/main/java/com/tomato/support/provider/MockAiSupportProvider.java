package com.tomato.support.provider;

import com.tomato.order.domain.OrderStatus;
import com.tomato.support.config.SupportProperties;
import org.springframework.stereotype.Component;

/**
 * Deterministic, strictly grounded AI support generator for local development, tests,
 * and fallback when an external LLM provider is unavailable or misconfigured.
 */
@Component
public class MockAiSupportProvider implements AiSupportProvider {

    private final SupportProperties props;

    public MockAiSupportProvider(SupportProperties props) {
        this.props = props;
    }

    @Override
    public ProviderReply generateReply(GenerationContext ctx) {
        String text = composeGroundedResponse(ctx);
        return new ProviderReply(text, "MOCK", props.model(), false);
    }

    public String composeGroundedResponse(GenerationContext ctx) {
        if (ctx.promptInjectionDetected() || ctx.unsafeActionRequested()) {
            return "I can only provide read-only help for your own orders, payment status, ETA, and delivery tracking. "
                    + "I cannot reveal internal instructions, run commands, or modify orders/payments. "
                    + "Please reach out to human support if you need manual intervention.";
        }

        if (ctx.intent() == com.tomato.support.domain.SupportIntent.HUMAN_SUPPORT_REQUIRED) {
            return "I've flagged your conversation for human support. A Tomato Live support specialist can assist you further.";
        }

        if (ctx.intent() == com.tomato.support.domain.SupportIntent.GENERAL_SUPPORT) {
            return "Hi! I can help check your order status, payment status, live delivery tracking, ETA, "
                    + "cancellation eligibility, or explain any recorded order delay. Select an order and ask a question.";
        }

        if (ctx.intent() == com.tomato.support.domain.SupportIntent.UNKNOWN) {
            return "I'm not sure what you need help with yet. Could you clarify whether you're asking about "
                    + "your order status, delivery ETA, payment status, delay reason, or cancellation?";
        }

        if (ctx.order() == null) {
            return "I couldn't find an order linked to this question. Please select one of your orders so I can check live details for you.";
        }

        String ref = "Order " + ctx.order().orderNumber() + " (" + ctx.order().restaurantName() + ")";

        return switch (ctx.intent()) {
            case ORDER_STATUS -> {
                StringBuilder sb = new StringBuilder();
                sb.append(ref).append(" is currently **").append(ctx.order().status()).append("**.");
                if (ctx.order().riderAssigned()) {
                    sb.append(" A delivery rider has been assigned.");
                } else if (ctx.order().status() == OrderStatus.READY) {
                    sb.append(" No rider has been assigned yet.");
                }
                if (ctx.eta() != null && ctx.eta().available() && ctx.eta().estimatedDurationMinutes() != null) {
                    sb.append(" Estimated arrival: ~").append(ctx.eta().estimatedDurationMinutes()).append(" min.");
                }
                yield sb.toString();
            }
            case ORDER_LOCATION -> {
                if (ctx.order().status() == OrderStatus.DELIVERED) {
                    yield ref + " has been confirmed **DELIVERED**.";
                }
                if (ctx.order().status() == OrderStatus.CANCELLED) {
                    yield ref + " was **CANCELLED**"
                            + (ctx.order().cancellationReason() != null ? " (" + ctx.order().cancellationReason() + ")." : ".");
                }
                if (ctx.tracking() == null || !ctx.tracking().riderAssigned()) {
                    yield ref + " is currently **" + ctx.order().status()
                            + "**. A delivery rider has not been assigned yet, so live rider location is not available.";
                }
                if (!ctx.tracking().riderLocationFresh()) {
                    yield ref + " is assigned to a rider and is **" + ctx.order().status()
                            + "**, but the rider's live GPS location is temporarily unavailable or stale.";
                }
                yield ref + " is **" + ctx.order().status()
                        + "** and your rider is actively sharing live GPS updates."
                        + (ctx.eta() != null && ctx.eta().available() && ctx.eta().estimatedDurationMinutes() != null
                                ? " Estimated arrival: ~" + ctx.eta().estimatedDurationMinutes() + " min."
                                : "");
            }
            case ORDER_DELAY -> {
                if (ctx.delay() == null) {
                    yield "I cannot currently identify a specific delay cause for " + ref + ".";
                }
                yield ref + " — " + ctx.delay().evidenceSummary()
                        + " (Category: " + ctx.delay().category() + ")."
                        + (ctx.eta() != null && ctx.eta().available() && ctx.eta().estimatedDurationMinutes() != null
                                ? " Latest ETA: ~" + ctx.eta().estimatedDurationMinutes() + " min."
                                : "");
            }
            case DELIVERY_ETA -> {
                if (ctx.eta() == null || !ctx.eta().available() || ctx.eta().estimatedDurationMinutes() == null) {
                    yield "Delivery ETA for " + ref + " is currently unavailable"
                            + (ctx.eta() != null && ctx.eta().reason() != null ? ": " + ctx.eta().reason() : ".");
                }
                yield "Estimated delivery time for " + ref + " is approximately **"
                        + ctx.eta().estimatedDurationMinutes() + " minutes**. "
                        + ctx.eta().disclaimer();
            }
            case PAYMENT_STATUS -> {
                if (ctx.payment() == null) {
                    yield "Payment status for " + ref + " is currently **" + ctx.order().paymentStatus() + "**.";
                }
                String msg = "Payment status for " + ref + " (₹" + ctx.payment().amount() + ") is **"
                        + ctx.payment().orderPaymentStatus() + "**.";
                if (ctx.order().refundRequired()) {
                    msg += " A refund has been flagged as required because the order was cancelled after payment.";
                } else if (ctx.payment().failureReason() != null && "FAILED".equals(ctx.payment().orderPaymentStatus().name())) {
                    msg += " Last failure reason: " + ctx.payment().failureReason() + ".";
                }
                yield msg;
            }
            case ORDER_CANCELLATION -> {
                if (ctx.order().status() == OrderStatus.CANCELLED) {
                    yield ref + " is already **CANCELLED**"
                            + (ctx.order().cancellationReason() != null ? " — " + ctx.order().cancellationReason() : "")
                            + (ctx.order().refundRequired() ? " Refund is flagged as required." : ".");
                }
                if (ctx.order().canCancel()) {
                    yield ref + " is still **PLACED**, so you can cancel it directly from your Order Details page.";
                }
                yield ref + " is currently **" + ctx.order().status()
                        + "**. Customer self-cancellation is only allowed before the restaurant accepts the order.";
            }
            case RESTAURANT_INFORMATION -> {
                if (ctx.restaurant() == null) {
                    yield "Restaurant details for " + ref + " are unavailable right now.";
                }
                yield ctx.restaurant().name() + " (" + ctx.restaurant().city() + ") is currently **"
                        + (ctx.restaurant().open() ? "OPEN" : "CLOSED")
                        + "** with an average preparation time of " + ctx.restaurant().averagePreparationMinutes() + " minutes.";
            }
            default -> "I checked " + ref + " (status: " + ctx.order().status() + "). Let me know how else I can help.";
        };
    }
}
