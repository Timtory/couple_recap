package com.ourmoments.place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "geocode_cache")
public class GeocodeCache {

    @Id
    private UUID id;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(nullable = false, precision = 8, scale = 4)
    private BigDecimal latitudeKey;

    @Column(nullable = false, precision = 8, scale = 4)
    private BigDecimal longitudeKey;

    @Column(length = 2)
    private String countryCode;

    @Column(length = 80)
    private String countryName;

    @Column(length = 80)
    private String admin1;

    @Column(length = 80)
    private String admin2;

    @Column(length = 200)
    private String address;

    @Column(length = 120)
    private String placeName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String rawJson;

    @Column(nullable = false)
    private Instant fetchedAt;

    protected GeocodeCache() {
    }

    public static GeocodeCache create(
            String provider,
            BigDecimal latitudeKey,
            BigDecimal longitudeKey,
            String countryCode,
            String countryName,
            String admin1,
            String admin2,
            String address,
            String placeName,
            String rawJson) {
        GeocodeCache cache = new GeocodeCache();
        cache.id = UUID.randomUUID();
        cache.provider = provider;
        cache.latitudeKey = latitudeKey;
        cache.longitudeKey = longitudeKey;
        cache.countryCode = countryCode;
        cache.countryName = countryName;
        cache.admin1 = admin1;
        cache.admin2 = admin2;
        cache.address = address;
        cache.placeName = placeName;
        cache.rawJson = rawJson == null || rawJson.isBlank() ? "{}" : rawJson;
        cache.fetchedAt = Instant.now();
        return cache;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getCountryName() {
        return countryName;
    }

    public String getAdmin1() {
        return admin1;
    }

    public String getAdmin2() {
        return admin2;
    }

    public String getAddress() {
        return address;
    }

    public String getPlaceName() {
        return placeName;
    }
}
