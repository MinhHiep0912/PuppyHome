package com.puppyshome.backend.fulfillment;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FulfillmentPeriodCalculatorTests {

    private final FulfillmentPeriodCalculator calculator =
            new FulfillmentPeriodCalculator();

    @Test
    void periodsUseTheExistingF09ResetBoundary() {
        var periods = calculator.computePeriods(
                LocalDateTime.of(2026, 1, 10, 15, 0),
                LocalDateTime.of(2026, 1, 12, 10, 0));

        assertEquals(2, periods.size());
        assertEquals(LocalDate.of(2026, 1, 10), periods.get(0).serviceDate());
        assertEquals(
                LocalDateTime.of(2026, 1, 11, 15, 0),
                periods.get(0).end());
        assertEquals(LocalDate.of(2026, 1, 11), periods.get(1).serviceDate());
        assertEquals(
                LocalDateTime.of(2026, 1, 12, 10, 0),
                periods.get(1).end());
    }
}
