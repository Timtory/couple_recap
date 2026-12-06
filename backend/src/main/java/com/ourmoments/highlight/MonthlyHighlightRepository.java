package com.ourmoments.highlight;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MonthlyHighlightRepository extends JpaRepository<MonthlyHighlight, MonthlyHighlight.Key> {
}
