package com.mnjlabs.sclad.controller;

import com.mnjlabs.sclad.dto.request.EmployeeRequest;
import com.mnjlabs.sclad.dto.request.FieldEmployeeRequest;
import com.mnjlabs.sclad.dto.request.JobRoleRequest;
import com.mnjlabs.sclad.dto.request.PackageTypeRequest;
import com.mnjlabs.sclad.dto.response.EmployeeResponse;
import com.mnjlabs.sclad.dto.response.JobRoleResponse;
import com.mnjlabs.sclad.dto.response.PackageTypeResponse;
import com.mnjlabs.sclad.service.EmployeeService;
import com.mnjlabs.sclad.service.JobRoleService;
import com.mnjlabs.sclad.service.PackageTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin-managed lists: job roles, employees and package types.
 * Reading is open to every signed-in user (the form needs them); changes need ADMIN (see SecurityConfig). The one exception
 * is {@code /employees/from-report}: a name typed into a report field can be added to that field's role by everyone.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Directory", description = "Employees, job roles (תפקידים) and package types")
public class DirectoryController {

    private final JobRoleService roles;
    private final EmployeeService employees;
    private final PackageTypeService packageTypes;

    public DirectoryController(JobRoleService roles, EmployeeService employees, PackageTypeService packageTypes) {
        this.roles = roles;
        this.employees = employees;
        this.packageTypes = packageTypes;
    }

    // ------------------------------------------------------------------ job roles
    @GetMapping("/job-roles")
    @Operation(summary = "All job roles with their employee count")
    public List<JobRoleResponse> roles() {
        return roles.list();
    }

    @PostMapping("/job-roles")
    @ResponseStatus(HttpStatus.CREATED)
    public JobRoleResponse createRole(@Valid @RequestBody JobRoleRequest req) {
        return roles.create(req);
    }

    @PutMapping("/job-roles/{id}")
    public JobRoleResponse updateRole(@PathVariable Long id, @Valid @RequestBody JobRoleRequest req) {
        return roles.update(id, req);
    }

    @DeleteMapping("/job-roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRole(@PathVariable Long id) {
        roles.delete(id);
    }

    // ------------------------------------------------------------------ employees
    @GetMapping("/employees")
    @Operation(summary = "All employees (active and inactive) with their role ids")
    public List<EmployeeResponse> employees() {
        return employees.list();
    }

    @PostMapping("/employees")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeResponse createEmployee(@Valid @RequestBody EmployeeRequest req) {
        return employees.create(req);
    }

    @PostMapping("/employees/from-report")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a name typed into a people field to the role of that field (every signed-in user)")
    public EmployeeResponse addEmployeeFromReport(@Valid @RequestBody FieldEmployeeRequest req) {
        return employees.addToField(req);
    }

    @PutMapping("/employees/{id}")
    public EmployeeResponse updateEmployee(@PathVariable Long id, @Valid @RequestBody EmployeeRequest req) {
        return employees.update(id, req);
    }

    @DeleteMapping("/employees/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEmployee(@PathVariable Long id) {
        employees.delete(id);
    }

    // ------------------------------------------------------------------ package types
    @GetMapping("/package-types")
    @Operation(summary = "All package types (the form shows the active ones)")
    public List<PackageTypeResponse> packageTypes() {
        return packageTypes.list();
    }

    @PostMapping("/package-types")
    @ResponseStatus(HttpStatus.CREATED)
    public PackageTypeResponse createPackageType(@Valid @RequestBody PackageTypeRequest req) {
        return packageTypes.create(req);
    }

    @PutMapping("/package-types/{id}")
    @Operation(summary = "Update name, icon, default quantity, order or active flag (the code never changes)")
    public PackageTypeResponse updatePackageType(@PathVariable Long id, @Valid @RequestBody PackageTypeRequest req) {
        return packageTypes.update(id, req);
    }

    @DeleteMapping("/package-types/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an unused package type (409 when report lines use it — deactivate it instead)")
    public void deletePackageType(@PathVariable Long id) {
        packageTypes.delete(id);
    }
}
