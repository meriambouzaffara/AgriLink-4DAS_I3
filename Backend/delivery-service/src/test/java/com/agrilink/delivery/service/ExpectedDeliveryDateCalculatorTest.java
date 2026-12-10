package com.agrilink.delivery.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpectedDeliveryDateCalculatorTest {

    @Test
    void calculateDefaultExpectedDeliveryDate_shouldReturnUtcDateThreeDaysInFuture() {
        ExpectedDeliveryDateCalculator calculator = new ExpectedDeliveryDateCalculator(3, "UTC");

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime calculated = calculator.calculateDefaultExpectedDeliveryDate();
        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC);

        assertThat(calculator.getDefaultDays()).isEqualTo(3);
        assertThat(calculator.getZoneId()).isEqualTo(ZoneId.of("UTC"));
        assertThat(calculated).isAfterOrEqualTo(before.plusDays(3).minusSeconds(2));
        assertThat(calculated).isBeforeOrEqualTo(after.plusDays(3).plusSeconds(2));
    }

    @Test
    void constructor_shouldRejectNonPositiveDays() {
        assertThatThrownBy(() -> new ExpectedDeliveryDateCalculator(0, "UTC"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
