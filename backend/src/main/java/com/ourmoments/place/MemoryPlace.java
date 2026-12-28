package com.ourmoments.place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "memory_places")
public class MemoryPlace {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID memoryId;

    @Column(nullable = false)
    private UUID placeId;

    @Column(nullable = false)
    private int position;

    @Column(length = 200)
    private String note;

    protected MemoryPlace() {
    }

    public MemoryPlace(UUID memoryId, UUID placeId, int position) {
        this.id = UUID.randomUUID();
        this.memoryId = memoryId;
        this.placeId = placeId;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMemoryId() {
        return memoryId;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public void setPlaceId(UUID placeId) {
        this.placeId = placeId;
    }

    public int getPosition() {
        return position;
    }
}
