package com.mnjlabs.sclad.dto.request;

import com.mnjlabs.sclad.domain.ReportField;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A name typed into a people field of the report that should be offered there from now on. */
public record FieldEmployeeRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotNull ReportField reportField
) {
}
