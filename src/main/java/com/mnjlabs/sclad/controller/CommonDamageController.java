package com.mnjlabs.sclad.controller;

import com.mnjlabs.sclad.dto.request.CommonDamageRequest;
import com.mnjlabs.sclad.dto.request.ReportDamageRequest;
import com.mnjlabs.sclad.dto.response.CommonDamageResponse;
import com.mnjlabs.sclad.service.CommonDamageService;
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

/** Common damage remarks. Everyone signed in reads them and adds one from a report; other changes need ADMIN (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/common-damages")
@Tag(name = "Common damages", description = "Damage remarks offered in the report")
public class CommonDamageController {

    private final CommonDamageService damages;

    public CommonDamageController(CommonDamageService damages) {
        this.damages = damages;
    }

    @GetMapping
    @Operation(summary = "All common damages, including inactive ones")
    public List<CommonDamageResponse> list() {
        return damages.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a common damage (ADMIN)")
    public CommonDamageResponse create(@Valid @RequestBody CommonDamageRequest req) {
        return damages.create(req);
    }

    @PostMapping("/from-report")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a damage typed in a report (every signed-in user)")
    public CommonDamageResponse addFromReport(@Valid @RequestBody ReportDamageRequest req) {
        return damages.addFromReport(req.text());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a common damage (ADMIN)")
    public CommonDamageResponse update(@PathVariable Long id, @Valid @RequestBody CommonDamageRequest req) {
        return damages.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a common damage (ADMIN); reports keep their text")
    public void delete(@PathVariable Long id) {
        damages.delete(id);
    }
}
