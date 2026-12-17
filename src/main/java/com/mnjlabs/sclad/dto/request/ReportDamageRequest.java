package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A damage typed in a report. {@code lang}: the screen language it was typed on; may be left out. */
public record ReportDamageRequest(
        @NotBlank @Size(max = 200) String text,
        @Pattern(regexp = "he|en|ru") String lang
) {
}
