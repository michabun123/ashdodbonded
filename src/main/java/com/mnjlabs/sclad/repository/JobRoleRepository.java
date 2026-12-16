package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.JobRole;
import com.mnjlabs.sclad.domain.ReportField;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobRoleRepository extends JpaRepository<JobRole, Long> {

    List<JobRole> findAllByOrderBySortOrderAscNameAsc();

    /** The role that fills a report field; the first one in the admin's order when there are several. */
    Optional<JobRole> findFirstByReportFieldAndActiveTrueOrderBySortOrderAscNameAsc(ReportField reportField);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
