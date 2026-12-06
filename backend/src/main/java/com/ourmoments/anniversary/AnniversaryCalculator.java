package com.ourmoments.anniversary;

import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class AnniversaryCalculator {

    private AnniversaryCalculator() {
    }

    public static Integer daysTogether(LocalDate start, LocalDate today) {
        if (start == null || start.isAfter(today)) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(start, today) + 1);
    }

    public static Integer daysUntilStart(LocalDate start, LocalDate today) {
        if (start == null || !start.isAfter(today)) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(today, start));
    }

    public static LocalDate nthDay(LocalDate start, int dayNumber) {
        return start.plusDays(dayNumber - 1L);
    }

    public static LocalDate yearlyAnniversary(LocalDate start, int years) {
        return start.plusYears(years);
    }

    public static List<Upcoming> upcoming(LocalDate start, LocalDate today, List<Rule> custom, int limit) {
        List<Upcoming> items = new ArrayList<>();
        if (start != null) {
            addDayCounts(items, start, today);
            addYearlies(items, start, today);
        }
        for (Rule rule : custom) {
            LocalDate occursOn = nextOccurrence(rule, today);
            if (occursOn != null) {
                items.add(new Upcoming(
                        "CUSTOM",
                        rule.kind(),
                        rule.title(),
                        occursOn,
                        daysUntil(today, occursOn),
                        rule.id()));
            }
        }
        items.sort(Comparator.comparing(Upcoming::occursOn).thenComparing(Upcoming::title));
        if (items.size() <= limit) {
            return List.copyOf(items);
        }
        return List.copyOf(items.subList(0, limit));
    }

    private static void addDayCounts(List<Upcoming> items, LocalDate start, LocalDate today) {
        Integer together = daysTogether(start, today);
        int first = 100;
        if (together != null) {
            first = together % 100 == 0 ? together : ((together / 100) + 1) * 100;
            if (first < 100) {
                first = 100;
            }
        }
        for (int offset = 0; offset < 16; offset++) {
            int dayNumber = first + offset * 100;
            LocalDate occursOn = nthDay(start, dayNumber);
            if (!occursOn.isBefore(today)) {
                items.add(new Upcoming(
                        "SYSTEM", "DAY_COUNT", dayNumber + "일", occursOn, daysUntil(today, occursOn), null));
            }
        }
    }

    private static void addYearlies(List<Upcoming> items, LocalDate start, LocalDate today) {
        for (int year = 1; year <= 8; year++) {
            LocalDate occursOn = yearlyAnniversary(start, year);
            if (!occursOn.isBefore(today)) {
                items.add(new Upcoming(
                        "SYSTEM", "YEARLY", year + "주년", occursOn, daysUntil(today, occursOn), null));
            }
        }
    }

    static LocalDate nextOccurrence(Rule rule, LocalDate today) {
        if ("ONCE".equals(rule.recurrence())) {
            if (rule.occursOn() == null || rule.occursOn().isBefore(today)) {
                return null;
            }
            return rule.occursOn();
        }
        LocalDate thisYear = annualDate(today.getYear(), rule.month(), rule.day());
        if (!thisYear.isBefore(today)) {
            return thisYear;
        }
        return annualDate(today.getYear() + 1, rule.month(), rule.day());
    }

    static LocalDate annualDate(int year, int month, int day) {
        if (month == 2 && day == 29 && !Year.isLeap(year)) {
            return LocalDate.of(year, 2, 28);
        }
        return LocalDate.of(year, month, day);
    }

    private static int daysUntil(LocalDate today, LocalDate occursOn) {
        return Math.toIntExact(ChronoUnit.DAYS.between(today, occursOn));
    }

    public record Rule(
            UUID id,
            String kind,
            String title,
            String recurrence,
            Integer month,
            Integer day,
            LocalDate occursOn) {
    }

    public record Upcoming(
            String source,
            String kind,
            String title,
            LocalDate occursOn,
            int daysUntil,
            UUID id) {
    }
}
