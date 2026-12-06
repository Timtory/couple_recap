package com.ourmoments.couple;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoupleMemberRepository extends JpaRepository<CoupleMember, CoupleMember.MemberId> {

    Optional<CoupleMember> findByUserId(UUID userId);

    List<CoupleMember> findByCoupleId(UUID coupleId);

    long countByCoupleId(UUID coupleId);

    boolean existsByUserId(UUID userId);
}
