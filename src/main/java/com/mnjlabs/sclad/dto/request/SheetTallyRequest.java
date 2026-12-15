package com.mnjlabs.sclad.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** A sheet to load. Items are numbered 1, 2, 3... in the order given (a report has at most 15 lines). */
public record SheetTallyRequest(
        @NotBlank @Size(max = 20) String containerNumber,
        @Size(max = 10) String containerLength,
        @Size(max = 50) String manifest,
        @Size(max = 50) String internalFile,
        @Size(max = 50) String agentDeal,
        @Size(max = 80) String vesselName,
        @Size(max = 17) String voyage,
        @Size(max = 50) String loadingPort,
        @Size(max = 100) String shipAgent,
        @Size(max = 100) String mainForwarder,
        @Size(max = 50) String declaredSeal,
        @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal declaredWeightKg,
        @Size(max = 60) String barcode,
        LocalDateTime printedAt,
        @NotEmpty @Size(max = 15) List<@Valid SheetItemRequest> items
) {
}
