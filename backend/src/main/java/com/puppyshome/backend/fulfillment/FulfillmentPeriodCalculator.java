package com.puppyshome.backend.fulfillment;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class FulfillmentPeriodCalculator {

    private static final LocalTime RESET_TIME = LocalTime.of(15, 0);

    public List<Period> computePeriods(
            LocalDateTime startAt,
            LocalDateTime endAt) {
        List<Period> periods = new ArrayList<>();
        LocalDateTime cursor = startAt;
        LocalDate serviceDate = startAt.toLocalDate();
        while (cursor.isBefore(endAt)) {
            LocalDateTime boundary = nextResetBoundary(cursor);
            LocalDateTime periodEnd = boundary.isBefore(endAt) ? boundary : endAt;
            periods.add(new Period(serviceDate, cursor, periodEnd));
            cursor = boundary;
            serviceDate = serviceDate.plusDays(1);
        }
        return List.copyOf(periods);
    }

    public record Period(
            LocalDate serviceDate,
            LocalDateTime start,
            LocalDateTime end) {
    }

    private LocalDateTime nextResetBoundary(LocalDateTime time) {
        LocalDateTime candidate = time.toLocalDate().atTime(RESET_TIME);
        return candidate.isAfter(time) ? candidate : candidate.plusDays(1);
    }
}
