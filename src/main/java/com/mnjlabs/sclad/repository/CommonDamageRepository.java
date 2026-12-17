package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.CommonDamage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CommonDamageRepository extends JpaRepository<CommonDamage, Long> {

    List<CommonDamage> findAllByOrderBySortOrderAscTextAsc();

    /** The remarks that have this text in any language. */
    @Query("select d from CommonDamage d where lower(d.text) = lower(:text) or lower(d.textEn) = lower(:text) or lower(d.textRu) = lower(:text) order by d.id")
    List<CommonDamage> findAllByAnyText(@Param("text") String text);

    Optional<CommonDamage> findFirstByOrderBySortOrderDesc();
}
