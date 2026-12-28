package com.ourmoments.recap;

import com.ourmoments.couple.Couple;
import java.time.DateTimeException;
import java.time.LocalDate;

public final class RecapPeriods {

    private RecapPeriods() {
    }

    public static LocalDate quarterStart(int year, int quarter) {
        return LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
    }

    public static LocalDate quarterEnd(int year, int quarter) {
        return quarterStart(year, quarter).plusMonths(3).minusDays(1);
    }

    public static LocalDate quarterPublishOn(int year, int quarter) {
        return quarterEnd(year, quarter).plusDays(1);
    }

    public static LocalDate yearlyPublishOn(Couple couple, int year) {
        int publishYear = couple.isYearlyRecapNextYear() ? year + 1 : year;
        try {
            return LocalDate.of(publishYear, couple.getYearlyRecapMonth(), couple.getYearlyRecapDay());
        } catch (DateTimeException exception) {
            return LocalDate.of(publishYear, couple.getYearlyRecapMonth(), 1)
                    .plusMonths(1)
                    .minusDays(1);
        }
    }

    public static String title(String recapType, int year, Short quarter) {
        if ("YEARLY".equals(recapType)) {
            return year + " 연말결산";
        }
        return year + "년 " + quarter + "분기";
    }
}
