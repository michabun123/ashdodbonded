package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TallyLineRequest(
        @Min(1) @Max(15) int lineNo,
        @Size(max = 50) String packageType,
        @Size(max = 255) String marks,
        @Size(max = 100) List<@PositiveOrZero Integer> counts,
        @PositiveOrZero Integer pallets,
        @Size(max = 500) String note,
        Boolean approved,
        Boolean issue,
        @PositiveOrZero Integer labelsPrinted,
        Boolean partial
) {
    public TallyLineRequest(int lineNo, String packageType, String marks, List<Integer> counts, Integer pallets) {
        this(lineNo, packageType, marks, counts, pallets, null, null, null, null, null);
    }
}
