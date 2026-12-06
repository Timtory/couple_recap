package com.ourmoments.memory;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemoryTagRepository extends JpaRepository<MemoryTag, MemoryTag.LinkId> {

    List<MemoryTag> findByMemoryId(UUID memoryId);

    List<MemoryTag> findByTagId(UUID tagId);

    void deleteByMemoryId(UUID memoryId);
}
