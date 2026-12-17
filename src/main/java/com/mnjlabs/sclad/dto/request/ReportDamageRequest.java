package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A damage typed in a report that should be offered from now on. */
public record ReportDamageRequest(@NotBlank @Size(max = 200) String text) {
}
