package com.ourmoments.memory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TagRepository extends JpaRepository<Tag, UUID> {

    List<Tag> findByCoupleIdOrderByNameAsc(UUID coupleId);

    @Query("select t from Tag t where t.coupleId = :coupleId and lower(t.name) = lower(:name)")
    Optional<Tag> findNamed(UUID coupleId, String name);

    @Query("select t from Tag t where t.coupleId = :coupleId and lower(t.name) = lower(:name)")
    List<Tag> exact(UUID coupleId, String name);
}
