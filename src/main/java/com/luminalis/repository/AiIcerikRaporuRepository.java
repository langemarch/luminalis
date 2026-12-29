package com.luminalis.repository;

import com.luminalis.entity.AiIcerikRaporu;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiIcerikRaporuRepository extends JpaRepository<AiIcerikRaporu, Long> {
    void deleteByReporterEmail(String reporterEmail);
}
