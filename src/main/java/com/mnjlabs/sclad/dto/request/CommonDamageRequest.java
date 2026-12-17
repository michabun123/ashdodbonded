package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Order and active may be left out: a new remark goes to the end of the list and is active. */
public record CommonDamageRequest(
        @NotBlank @Size(max = 200) String text,
        Integer sortOrder,
        Boolean active
) {
}
