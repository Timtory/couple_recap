package com.ourmoments.place;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Geo {

    public static final String UNNAMED = "이름 없는 장소";

    private static final double EARTH_METERS = 6_371_008.8;

    private Geo() {
    }

    public static double meters(BigDecimal latitude, BigDecimal longitude, BigDecimal otherLatitude, BigDecimal otherLongitude) {
        double lat1 = Math.toRadians(latitude.doubleValue());
        double lat2 = Math.toRadians(otherLatitude.doubleValue());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(otherLongitude.doubleValue() - longitude.doubleValue());
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_METERS * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static BigDecimal key(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    public static BigDecimal coordinate(BigDecimal value) {
        return value.setScale(7, RoundingMode.HALF_UP);
    }

    public static boolean valid(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }
        double lat = latitude.doubleValue();
        double lon = longitude.doubleValue();
        return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    public static String regionKey(String countryCode, String admin1, String admin2) {
        if (countryCode == null || countryCode.isBlank()) {
            return null;
        }
        String country = countryCode.trim().toUpperCase();
        String first = admin1 == null ? "" : admin1.trim();
        if ("KR".equals(country)) {
            String second = admin2 == null ? "" : admin2.trim();
            return country + "|" + first + "|" + second;
        }
        return country + "|" + first;
    }
}
