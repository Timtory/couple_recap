package com.ourmoments.memory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "tags")
public class Tag {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false, length = 30)
    private String name;

    protected Tag() {
    }

    public Tag(UUID id, UUID coupleId, String name) {
        this.id = id;
        this.coupleId = coupleId;
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
