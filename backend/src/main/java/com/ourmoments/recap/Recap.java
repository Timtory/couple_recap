package com.ourmoments.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "recaps")
public class Recap {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false, length = 16)
    private String recapType;

    @Column(nullable = false)
    private int year;

    private Short quarter;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false)
    private LocalDate cutoffOn;

    @Column(nullable = false)
    private boolean partial;

    @Column(nullable = false)
    private LocalDate publishOn;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private int version;

    @Column(name = "is_current", nullable = false)
    private boolean current;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String snapshot;

    @Column(nullable = false)
    private int schemaVersion;

    private Instant generatedAt;

    @Column(length = 300)
    private String errorMessage;

    @Column(nullable = false, length = 16)
    private String triggeredBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Recap() {
    }

    public static Recap scheduled(
            UUID coupleId,
            String recapType,
            int year,
            Short quarter,
            LocalDate periodStart,
            LocalDate periodEnd,
            LocalDate publishOn) {
        Recap recap = new Recap();
        recap.coupleId = coupleId;
        recap.recapType = recapType;
        recap.year = year;
        recap.quarter = quarter;
        recap.periodStart = periodStart;
        recap.periodEnd = periodEnd;
        recap.cutoffOn = periodEnd;
        recap.partial = false;
        recap.publishOn = publishOn;
        recap.status = "SCHEDULED";
        recap.version = 1;
        recap.current = true;
        recap.schemaVersion = 1;
        recap.triggeredBy = "SCHEDULER";
        return recap;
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

    public UUID getCoupleId() {
        return coupleId;
    }

    public String getRecapType() {
        return recapType;
    }

    public int getYear() {
        return year;
    }

    public Short getQuarter() {
        return quarter;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public LocalDate getCutoffOn() {
        return cutoffOn;
    }

    public void setCutoffOn(LocalDate cutoffOn) {
        this.cutoffOn = cutoffOn;
    }

    public boolean isPartial() {
        return partial;
    }

    public void setPartial(boolean partial) {
        this.partial = partial;
    }

    public LocalDate getPublishOn() {
        return publishOn;
    }

    public void setPublishOn(LocalDate publishOn) {
        this.publishOn = publishOn;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isCurrent() {
        return current;
    }

    public void setCurrent(boolean current) {
        this.current = current;
    }

    public String getSnapshot() {
        return snapshot;
    }

    public void setSnapshot(String snapshot) {
        this.snapshot = snapshot;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(Instant generatedAt) {
        this.generatedAt = generatedAt;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public void setTriggeredBy(String triggeredBy) {
        this.triggeredBy = triggeredBy;
    }
}
