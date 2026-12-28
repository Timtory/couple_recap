package com.ourmoments.place;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisitRepository extends JpaRepository<Visit, UUID> {

    List<Visit> findByCoupleId(UUID coupleId);

    List<Visit> findByPlaceId(UUID placeId);

    void deleteByPlaceId(UUID placeId);
}
