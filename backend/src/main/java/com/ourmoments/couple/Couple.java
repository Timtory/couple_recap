package com.ourmoments.couple;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "couples")
public class Couple {

    @Id
    private UUID id;

    @Column(length = 40)
    private String displayName;

    @Column(length = 255)
    private String profileImagePath;

    private LocalDate relationshipStartedOn;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(name = "place_group_radius_m")
    private Integer placeGroupRadiusM;

    @Column(precision = 10, scale = 7)
    private BigDecimal homeLatitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal homeLongitude;

    @Column(length = 80)
    private String homeLabel;

    @Column(name = "yearly_recap_month", nullable = false)
    private short yearlyRecapMonth;

    @Column(name = "yearly_recap_day", nullable = false)
    private short yearlyRecapDay;

    @Column(name = "yearly_recap_next_year", nullable = false)
    private boolean yearlyRecapNextYear;

    @Column(name = "recap_audio_path")
    private String recapAudioPath;

    @Column(name = "recap_audio_mime", length = 64)
    private String recapAudioMime;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Couple() {
    }

    public static Couple create(String displayName, LocalDate relationshipStartedOn) {
        Couple couple = new Couple();
        couple.displayName = displayName;
        couple.relationshipStartedOn = relationshipStartedOn;
        couple.timezone = "Asia/Seoul";
        couple.placeGroupRadiusM = 100;
        couple.yearlyRecapMonth = 12;
        couple.yearlyRecapDay = 25;
        couple.yearlyRecapNextYear = false;
        return couple;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getProfileImagePath() {
        return profileImagePath;
    }

    public void setProfileImagePath(String profileImagePath) {
        this.profileImagePath = profileImagePath;
    }

    public LocalDate getRelationshipStartedOn() {
        return relationshipStartedOn;
    }

    public void setRelationshipStartedOn(LocalDate relationshipStartedOn) {
        this.relationshipStartedOn = relationshipStartedOn;
    }

    public String getTimezone() {
        return timezone;
    }

    public Integer getPlaceGroupRadiusM() {
        return placeGroupRadiusM;
    }

    public void setPlaceGroupRadiusM(Integer placeGroupRadiusM) {
        this.placeGroupRadiusM = placeGroupRadiusM;
    }

    public BigDecimal getHomeLatitude() {
        return homeLatitude;
    }

    public void setHomeLatitude(BigDecimal homeLatitude) {
        this.homeLatitude = homeLatitude;
    }

    public BigDecimal getHomeLongitude() {
        return homeLongitude;
    }

    public void setHomeLongitude(BigDecimal homeLongitude) {
        this.homeLongitude = homeLongitude;
    }

    public String getHomeLabel() {
        return homeLabel;
    }

    public void setHomeLabel(String homeLabel) {
        this.homeLabel = homeLabel;
    }

    public short getYearlyRecapMonth() {
        return yearlyRecapMonth;
    }

    public void setYearlyRecapMonth(short yearlyRecapMonth) {
        this.yearlyRecapMonth = yearlyRecapMonth;
    }

    public short getYearlyRecapDay() {
        return yearlyRecapDay;
    }

    public void setYearlyRecapDay(short yearlyRecapDay) {
        this.yearlyRecapDay = yearlyRecapDay;
    }

    public boolean isYearlyRecapNextYear() {
        return yearlyRecapNextYear;
    }

    public void setYearlyRecapNextYear(boolean yearlyRecapNextYear) {
        this.yearlyRecapNextYear = yearlyRecapNextYear;
    }

    public String getRecapAudioPath() {
        return recapAudioPath;
    }

    public void setRecapAudioPath(String recapAudioPath) {
        this.recapAudioPath = recapAudioPath;
    }

    public String getRecapAudioMime() {
        return recapAudioMime;
    }

    public void setRecapAudioMime(String recapAudioMime) {
        this.recapAudioMime = recapAudioMime;
    }
}
