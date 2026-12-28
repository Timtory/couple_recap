package com.ourmoments.place;

import java.math.BigDecimal;

public interface GeocodeClient {

    boolean configured();

    GeocodeResult reverse(BigDecimal latitude, BigDecimal longitude);

    record GeocodeResult(
            String provider,
            String countryCode,
            String countryName,
            String admin1,
            String admin2,
            String address,
            String placeName,
            String rawJson) {
    }
}
