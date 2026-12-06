package com.ourmoments.anniversary;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnniversaryRepository extends JpaRepository<Anniversary, UUID> {

    List<Anniversary> findByCoupleIdOrderByCreatedAtAsc(UUID coupleId);

    Optional<Anniversary> findByIdAndCoupleId(UUID id, UUID coupleId);
}
