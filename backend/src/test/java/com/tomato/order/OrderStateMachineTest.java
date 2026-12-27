package com.tomato.order;

import com.tomato.common.exception.AppException;
import com.tomato.order.domain.OrderStateMachine;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStateMachineTest {

    @Test
    void allowsCoreLifecycleTransitions() {
        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.PLACED, OrderStatus.ACCEPTED, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).doesNotThrowAnyException();

        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.ACCEPTED, OrderStatus.PREPARING, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).doesNotThrowAnyException();

        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.PREPARING, OrderStatus.READY, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).doesNotThrowAnyException();

        // Direct ACCEPTED -> READY per state machine specification
        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.ACCEPTED, OrderStatus.READY, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).doesNotThrowAnyException();

        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.READY, OrderStatus.PICKED_UP, PaymentStatus.SUCCEEDED, "RIDER"
        )).doesNotThrowAnyException();

        assertThatCode(() -> OrderStateMachine.validateTransition(
                OrderStatus.PICKED_UP, OrderStatus.DELIVERED, PaymentStatus.SUCCEEDED, "RIDER"
        )).doesNotThrowAnyException();
    }

    @Test
    void rejectsAcceptingUnpaidOrder() {
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.PLACED, OrderStatus.ACCEPTED, PaymentStatus.PENDING, "RESTAURANT"
        ))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.PLACED, OrderStatus.ACCEPTED, PaymentStatus.FAILED, "RESTAURANT"
        ))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("SUCCEEDED");
    }

    @Test
    void rejectsDuplicateInvalidAndPostPickupCancellationTransitions() {
        // Duplicate
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.ACCEPTED, OrderStatus.ACCEPTED, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).isInstanceOf(AppException.class);

        // Skipping ACCEPTED
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.PLACED, OrderStatus.READY, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).isInstanceOf(AppException.class);

        // Cancellation after pickup
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.PICKED_UP, OrderStatus.CANCELLED, PaymentStatus.SUCCEEDED, "RESTAURANT"
        ))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("after pickup");

        // Customer cancellation after acceptance
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.ACCEPTED, OrderStatus.CANCELLED, PaymentStatus.SUCCEEDED, "CUSTOMER"
        ))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("PLACED");

        // Terminal states cannot transition
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.DELIVERED, OrderStatus.CANCELLED, PaymentStatus.SUCCEEDED, "ADMIN"
        )).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.CANCELLED, OrderStatus.ACCEPTED, PaymentStatus.SUCCEEDED, "RESTAURANT"
        )).isInstanceOf(AppException.class);
    }

    @Test
    void enforcesRolePermissionsOnTransitions() {
        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.PLACED, OrderStatus.ACCEPTED, PaymentStatus.SUCCEEDED, "CUSTOMER"
        ))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> OrderStateMachine.validateTransition(
                OrderStatus.READY, OrderStatus.PICKED_UP, PaymentStatus.SUCCEEDED, "RESTAURANT"
        ))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
