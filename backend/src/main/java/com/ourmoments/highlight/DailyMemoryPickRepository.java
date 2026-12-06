package com.ourmoments.highlight;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyMemoryPickRepository extends JpaRepository<DailyMemoryPick, DailyMemoryPick.Key> {

    List<DailyMemoryPick> findByCoupleIdAndPickDate(UUID coupleId, LocalDate pickDate);
}
