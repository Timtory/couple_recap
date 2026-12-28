package com.ourmoments.place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "places")
public class Place {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false, length = 120)
    private String name;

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

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(nullable = false, length = 16)
    private String source;

    private UUID geocodeCacheId;

    private UUID mergedIntoPlaceId;

    private Instant deletedAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected Place() {
    }

    public static Place auto(UUID coupleId, BigDecimal latitude, BigDecimal longitude, String name) {
        Place place = new Place();
        place.id = UUID.randomUUID();
        place.coupleId = coupleId;
        place.name = name;
        place.latitude = latitude;
        place.longitude = longitude;
        place.source = "AUTO";
        return place;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getCoupleId() {
        return coupleId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public void setCountryCode(String countryCode) {
        this.countryCode = countryCode;
    }

    public String getCountryName() {
        return countryName;
    }

    public void setCountryName(String countryName) {
        this.countryName = countryName;
    }

    public String getAdmin1() {
        return admin1;
    }

    public void setAdmin1(String admin1) {
        this.admin1 = admin1;
    }

    public String getAdmin2() {
        return admin2;
    }

    public void setAdmin2(String admin2) {
        this.admin2 = admin2;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public UUID getGeocodeCacheId() {
        return geocodeCacheId;
    }

    public void setGeocodeCacheId(UUID geocodeCacheId) {
        this.geocodeCacheId = geocodeCacheId;
    }

    public void setMergedIntoPlaceId(UUID mergedIntoPlaceId) {
        this.mergedIntoPlaceId = mergedIntoPlaceId;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
