package com.ourmoments.recap;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RecapRepository extends JpaRepository<Recap, UUID> {

    Optional<Recap> findByIdAndCoupleId(UUID id, UUID coupleId);

    List<Recap> findByCoupleIdOrderByYearDescVersionDesc(UUID coupleId);

    @Query("""
            select r from Recap r
            where r.coupleId = :coupleId and r.recapType = :recapType and r.year = :year
            and ((:quarter is null and r.quarter is null) or r.quarter = :quarter)
            and r.current = true
            """)
    Optional<Recap> findCurrent(UUID coupleId, String recapType, int year, Short quarter);

    @Query("""
            select r from Recap r
            where r.coupleId = :coupleId and r.recapType = :recapType and r.year = :year
            and ((:quarter is null and r.quarter is null) or r.quarter = :quarter)
            order by r.version desc
            """)
    List<Recap> findVersions(UUID coupleId, String recapType, int year, Short quarter);
}
