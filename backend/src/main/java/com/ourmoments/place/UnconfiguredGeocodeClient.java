package com.ourmoments.place;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class UnconfiguredGeocodeClient implements GeocodeClient {

    @Override
    public boolean configured() {
        return false;
    }

    @Override
    public GeocodeResult reverse(BigDecimal latitude, BigDecimal longitude) {
        return null;
    }
}
