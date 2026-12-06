package com.ourmoments.couple;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CoupleInvitationRepository extends JpaRepository<CoupleInvitation, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from CoupleInvitation invitation where invitation.codeHash = :codeHash")
    Optional<CoupleInvitation> findByCodeHashForUpdate(@Param("codeHash") String codeHash);

    Optional<CoupleInvitation> findByIdAndCoupleId(UUID id, UUID coupleId);
}
