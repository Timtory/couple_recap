package com.ourmoments.photo;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoMetadataRepository extends JpaRepository<PhotoMetadata, UUID> {
}
