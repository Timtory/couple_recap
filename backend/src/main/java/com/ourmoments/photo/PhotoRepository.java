package com.ourmoments.photo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PhotoRepository extends JpaRepository<Photo, UUID> {

    Optional<Photo> findByIdAndCoupleId(UUID id, UUID coupleId);

    Optional<Photo> findByCoupleIdAndContentHash(UUID coupleId, String contentHash);

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY' and p.takenOn is not null
            and (p.takenOn < :date or (p.takenOn = :date and p.id < :id))
            order by p.takenOn desc, p.id desc
            """)
    List<Photo> datedBefore(UUID coupleId, LocalDate date, UUID id, Pageable pageable);

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY' and p.takenOn is null
            and p.id < :id
            order by p.id desc
            """)
    List<Photo> undatedBefore(UUID coupleId, UUID id, Pageable pageable);

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            and p.takenOn >= :start and p.takenOn < :end
            and (p.takenOn < :date or (p.takenOn = :date and p.id < :id))
            order by p.takenOn desc, p.id desc
            """)
    List<Photo> inTakenRange(UUID coupleId, LocalDate start, LocalDate end, LocalDate date, UUID id, Pageable pageable);

    @Query("""
            select p.id from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            order by p.id
            """)
    List<UUID> readyIds(UUID coupleId);

    @Query("""
            select p.id from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY' and p.countedOn = :day
            order by p.id
            """)
    List<UUID> idsOn(UUID coupleId, LocalDate day);

    @Query("""
            select p.id from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            and p.countedOn >= :start and p.countedOn < :end
            order by p.id
            """)
    List<UUID> idsBetween(UUID coupleId, LocalDate start, LocalDate end);

    @Query("""
            select p.id from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            and p.countedOn < :before and month(p.countedOn) in :months
            order by p.id
            """)
    List<UUID> idsInMonthsBefore(UUID coupleId, LocalDate before, List<Integer> months);

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            and p.countedOn >= :start and p.countedOn < :end
            order by p.createdAt desc
            """)
    List<Photo> readyInRange(UUID coupleId, LocalDate start, LocalDate end);

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            and lower(coalesce(p.caption, '')) like lower(concat('%', :q, '%'))
            order by p.takenOn desc nulls last, p.id desc
            """)
    List<Photo> searchCaption(UUID coupleId, String q, Pageable pageable);

    @Query("""
            select count(p) from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY' and p.countedOn >= :start and p.countedOn < :end
            """)
    long countReadyInRange(UUID coupleId, LocalDate start, LocalDate end);

    List<Photo> findByCoupleIdAndDeletedAtIsNullAndStatusAndCountedOnGreaterThanEqualAndCountedOnLessThan(
            UUID coupleId, String status, LocalDate start, LocalDate end);

    List<Photo> findByDeletedAtBefore(Instant cutoff);

    @Query("select p.originalPath from Photo p")
    List<String> originalPaths();

    @Query("""
            select p from Photo p
            where p.coupleId = :coupleId and p.deletedAt is null and p.status = 'READY'
            order by p.createdAt desc
            """)
    List<Photo> recent(UUID coupleId, Pageable pageable);

    List<Photo> findByCoupleIdAndDeletedAtIsNull(UUID coupleId);

    List<Photo> findByCoupleIdAndPlaceIdAndDeletedAtIsNull(UUID coupleId, UUID placeId);

    List<Photo> findByPlaceIdAndDeletedAtIsNull(UUID placeId);
}
