package com.ourmoments.place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "visits")
public class Visit {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false)
    private UUID placeId;

    @Column(nullable = false)
    private LocalDate visitDate;

    protected Visit() {
    }

    public Visit(UUID coupleId, UUID placeId, LocalDate visitDate) {
        this.id = UUID.randomUUID();
        this.coupleId = coupleId;
        this.placeId = placeId;
        this.visitDate = visitDate;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public LocalDate getVisitDate() {
        return visitDate;
    }

    public UUID getCoupleId() {
        return coupleId;
    }
}
