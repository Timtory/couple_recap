package com.ourmoments.anniversary;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "anniversaries")
public class Anniversary {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(nullable = false, length = 40)
    private String title;

    @Column(nullable = false, length = 16)
    private String recurrence;

    private Integer month;

    private Integer day;

    private LocalDate occursOn;

    private UUID subjectUserId;

    @Column(nullable = false)
    private boolean notifyEnabled;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Anniversary() {
    }

    public static Anniversary create(
            UUID coupleId,
            String kind,
            String title,
            String recurrence,
            Integer month,
            Integer day,
            LocalDate occursOn,
            UUID subjectUserId) {
        Anniversary anniversary = new Anniversary();
        anniversary.coupleId = coupleId;
        anniversary.kind = kind;
        anniversary.title = title;
        anniversary.recurrence = recurrence;
        anniversary.month = month;
        anniversary.day = day;
        anniversary.occursOn = occursOn;
        anniversary.subjectUserId = subjectUserId;
        anniversary.notifyEnabled = true;
        return anniversary;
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

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getRecurrence() {
        return recurrence;
    }

    public void setRecurrence(String recurrence) {
        this.recurrence = recurrence;
    }

    public Integer getMonth() {
        return month;
    }

    public void setMonth(Integer month) {
        this.month = month;
    }

    public Integer getDay() {
        return day;
    }

    public void setDay(Integer day) {
        this.day = day;
    }

    public LocalDate getOccursOn() {
        return occursOn;
    }

    public void setOccursOn(LocalDate occursOn) {
        this.occursOn = occursOn;
    }

    public UUID getSubjectUserId() {
        return subjectUserId;
    }

    public void setSubjectUserId(UUID subjectUserId) {
        this.subjectUserId = subjectUserId;
    }

    public boolean isNotifyEnabled() {
        return notifyEnabled;
    }
}
