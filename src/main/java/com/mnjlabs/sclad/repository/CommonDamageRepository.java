package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.CommonDamage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommonDamageRepository extends JpaRepository<CommonDamage, Long> {

    List<CommonDamage> findAllByOrderBySortOrderAscTextAsc();

    Optional<CommonDamage> findFirstByTextIgnoreCase(String text);

    Optional<CommonDamage> findFirstByOrderBySortOrderDesc();
}
