package com.ourmoments.place;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GeocodeCacheRepository extends JpaRepository<GeocodeCache, java.util.UUID> {

    List<GeocodeCache> findByLatitudeKeyAndLongitudeKeyOrderByFetchedAtDesc(
            BigDecimal latitudeKey, BigDecimal longitudeKey, Pageable pageable);
}
