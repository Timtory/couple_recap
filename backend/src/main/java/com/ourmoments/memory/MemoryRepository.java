package com.ourmoments.memory;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MemoryRepository extends JpaRepository<Memory, UUID> {

    Optional<Memory> findByIdAndCoupleId(UUID id, UUID coupleId);

    @Query("""
            select count(distinct m.memoryDate) from Memory m
            where m.coupleId = :coupleId and m.deletedAt is null and m.memoryDate >= :start and m.memoryDate < :end
            """)
    long countDates(UUID coupleId, LocalDate start, LocalDate end);

    @Query("""
            select m from Memory m
            where m.coupleId = :coupleId and m.deletedAt is null
            and m.memoryDate >= :start and m.memoryDate < :end
            order by m.memoryDate desc, m.id desc
            """)
    List<Memory> between(UUID coupleId, LocalDate start, LocalDate end);

    @Query("""
            select m from Memory m
            where m.coupleId = :coupleId and m.deletedAt is null
            and (m.memoryDate < :date or (m.memoryDate = :date and m.id < :id))
            order by m.memoryDate desc, m.id desc
            """)
    List<Memory> before(UUID coupleId, LocalDate date, UUID id, Pageable pageable);

    @Query("""
            select m from Memory m
            where m.coupleId = :coupleId and m.deletedAt is null
            and (lower(m.title) like lower(concat('%', :q, '%')) or lower(coalesce(m.body, '')) like lower(concat('%', :q, '%')))
            order by m.memoryDate desc
            """)
    List<Memory> search(UUID coupleId, String q, Pageable pageable);

    @Query("""
            select m from Memory m
            where m.coupleId = :coupleId and m.deletedAt is null
            and m.memoryDate >= :start and m.memoryDate < :end
            and m.coverPhotoId is not null
            order by m.memoryDate desc, m.createdAt desc
            """)
    List<Memory> coversInRange(UUID coupleId, LocalDate start, LocalDate end);
}
