package com.ourmoments.place;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PlaceRepository extends JpaRepository<Place, UUID> {

    Optional<Place> findByIdAndCoupleId(UUID id, UUID coupleId);

    List<Place> findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID coupleId);

    @Query("""
            select place from Place place
            where place.coupleId = :coupleId and place.deletedAt is null
            and lower(place.name) like lower(concat('%', :term, '%'))
            order by place.name asc
            """)
    List<Place> search(UUID coupleId, String term, Pageable pageable);
}
