package com.ourmoments.anniversary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnniversaryCalculatorTest {

    @Test
    void startDayCountsAsOne() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        assertThat(AnniversaryCalculator.daysTogether(start, start)).isEqualTo(1);
        assertThat(AnniversaryCalculator.nthDay(start, 100)).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(AnniversaryCalculator.daysTogether(start, LocalDate.of(2026, 12, 6))).isEqualTo(340);
    }

    @Test
    void futureStartDoesNotCountTogetherDays() {
        LocalDate today = LocalDate.of(2026, 12, 6);
        LocalDate start = LocalDate.of(2026, 12, 31);
        assertThat(AnniversaryCalculator.daysTogether(start, today)).isNull();
        assertThat(AnniversaryCalculator.daysUntilStart(start, today)).isEqualTo(25);
    }

    @Test
    void leapDayAnniversaryFallsOnFebruary28InCommonYears() {
        LocalDate start = LocalDate.of(2024, 2, 29);
        assertThat(AnniversaryCalculator.yearlyAnniversary(start, 1)).isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(AnniversaryCalculator.yearlyAnniversary(start, 4)).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void upcomingIncludesTodayAndCustomDates() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate today = LocalDate.of(2026, 4, 10);
        UUID customId = UUID.randomUUID();
        List<AnniversaryCalculator.Upcoming> upcoming = AnniversaryCalculator.upcoming(
                start,
                today,
                List.of(new AnniversaryCalculator.Rule(
                        customId, "BIRTHDAY", "생일", "YEARLY", 4, 10, null)),
                5);

        assertThat(upcoming.get(0).title()).isEqualTo("100일");
        assertThat(upcoming.get(0).daysUntil()).isZero();
        assertThat(upcoming).anyMatch(item -> item.id() != null && item.id().equals(customId) && item.daysUntil() == 0);
    }
}
