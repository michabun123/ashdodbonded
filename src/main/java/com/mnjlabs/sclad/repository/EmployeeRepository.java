package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.Employee;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    @EntityGraph(attributePaths = "roles")
    List<Employee> findAllByOrderByFullNameAsc();

    boolean existsByFullNameIgnoreCase(String fullName);

    Optional<Employee> findFirstByFullNameIgnoreCase(String fullName);

    boolean existsByFullNameIgnoreCaseAndIdNot(String fullName, Long id);

    /** [roleId, number of employees] for every role that has employees. */
    @Query("select r.id, count(e) from Employee e join e.roles r group by r.id")
    List<Object[]> countPerRole();
}
