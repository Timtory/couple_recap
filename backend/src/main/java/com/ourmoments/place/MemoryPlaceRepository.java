package com.ourmoments.place;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemoryPlaceRepository extends JpaRepository<MemoryPlace, UUID> {

    List<MemoryPlace> findByMemoryIdOrderByPositionAsc(UUID memoryId);

    List<MemoryPlace> findByPlaceId(UUID placeId);

    void deleteByMemoryId(UUID memoryId);
}
