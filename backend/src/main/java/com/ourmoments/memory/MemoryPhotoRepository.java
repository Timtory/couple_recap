package com.ourmoments.memory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemoryPhotoRepository extends JpaRepository<MemoryPhoto, MemoryPhoto.LinkId> {

    Optional<MemoryPhoto> findByPhotoId(UUID photoId);

    List<MemoryPhoto> findByMemoryIdOrderByPositionAsc(UUID memoryId);

    void deleteByMemoryId(UUID memoryId);
}
