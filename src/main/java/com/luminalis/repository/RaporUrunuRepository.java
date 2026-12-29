package com.luminalis.repository;

import com.luminalis.entity.AnalizRaporu;
import com.luminalis.entity.RaporUrunu;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RaporUrunuRepository extends JpaRepository<RaporUrunu, Long> {
    void deleteByRapor(AnalizRaporu rapor);
}
