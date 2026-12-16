package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.Employee;
import com.mnjlabs.sclad.domain.JobRole;
import com.mnjlabs.sclad.dto.request.EmployeeRequest;
import com.mnjlabs.sclad.dto.request.FieldEmployeeRequest;
import com.mnjlabs.sclad.dto.response.EmployeeResponse;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.ConflictException;
import com.mnjlabs.sclad.exception.NotFoundException;
import com.mnjlabs.sclad.repository.EmployeeRepository;
import com.mnjlabs.sclad.repository.JobRoleRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * "עובדים" — the people the report's pickers suggest (work manager, storekeeper, forklift operators, workers).
 * Names in a report are plain text, so deleting an employee never changes existing reports.
 */
@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeService.class);

    private final EmployeeRepository employees;
    private final JobRoleRepository roles;
    private final CurrentUser currentUser;

    public EmployeeService(EmployeeRepository employees, JobRoleRepository roles, CurrentUser currentUser) {
        this.employees = employees;
        this.roles = roles;
        this.currentUser = currentUser;
    }

    public List<EmployeeResponse> list() {
        return employees.findAllByOrderByFullNameAsc().stream().map(EmployeeResponse::of).toList();
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest req) {
        String name = normalise(req.fullName());
        if (employees.existsByFullNameIgnoreCase(name)) {
            throw new ConflictException("error.employee.exists", "Employee " + name + " already exists", name);
        }
        Employee e = new Employee();
        apply(req, e, name);
        Employee saved = employees.save(e);
        log.info("Employee {} '{}' created by {}", saved.getId(), name, currentUser.username());
        return EmployeeResponse.of(saved);
    }

    /**
     * Adds the person typed into a report field to the role that fills this field. Open to every signed-in user, so it can
     * only do that: a known employee gets the role in addition, and one the admin switched off stays off.
     */
    @Transactional
    public EmployeeResponse addToField(FieldEmployeeRequest req) {
        String name = normalise(req.fullName());
        if (name.isEmpty()) {
            throw new BusinessValidationException("error.employee.name", "The name is empty");
        }
        JobRole role = roles.findFirstByReportFieldAndActiveTrueOrderBySortOrderAscNameAsc(req.reportField())
                .orElseThrow(() -> new NotFoundException(JobRoleService.NOT_FOUND, req.reportField()));
        Employee e = employees.findFirstByFullNameIgnoreCase(name).orElseGet(() -> {
            Employee added = new Employee();
            added.setFullName(name);
            return added;
        });
        if (!e.isActive()) {
            throw new ConflictException("error.employee.inactive", "Employee " + name + " is not active", name);
        }
        e.getRoles().add(role);
        Employee saved = employees.save(e);
        log.info("Employee {} '{}' added to role '{}' from a report by {}", saved.getId(), name, role.getName(), currentUser.username());
        return EmployeeResponse.of(saved);
    }

    @Transactional
    public EmployeeResponse update(Long id, EmployeeRequest req) {
        Employee e = find(id);
        String name = normalise(req.fullName());
        if (employees.existsByFullNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("error.employee.exists", "Employee " + name + " already exists", name);
        }
        apply(req, e, name);
        log.info("Employee {} '{}' updated by {}", id, name, currentUser.username());
        return EmployeeResponse.of(e);
    }

    @Transactional
    public void delete(Long id) {
        Employee e = find(id);
        employees.delete(e);
        log.info("Employee {} '{}' deleted by {}", id, e.getFullName(), currentUser.username());
    }

    private Employee find(Long id) {
        return employees.findById(id).orElseThrow(() -> new NotFoundException("error.employee.notFound", id));
    }

    private void apply(EmployeeRequest req, Employee e, String name) {
        e.setFullName(name);
        e.setPhone(JobRoleService.blankToNull(req.phone()));
        if (req.active() != null) {
            e.setActive(req.active());
        }
        Set<JobRole> chosen = new LinkedHashSet<>();
        if (req.roleIds() != null) {
            for (Long roleId : new LinkedHashSet<>(req.roleIds())) {
                chosen.add(roles.findById(roleId)
                        .orElseThrow(() -> new NotFoundException(JobRoleService.NOT_FOUND, roleId)));
            }
        }
        e.setRoles(chosen);
    }

    /** Names are joined with ", " in report fields, so a comma inside a name is not allowed. */
    private static String normalise(String fullName) {
        return fullName.replace(',', ' ').strip().replaceAll("\\s+", " ");
    }
}
