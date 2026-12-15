package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SheetItemRequest(
        @Size(max = 50) String itemRef,
        @Size(max = 100) String forwarder,
        @Size(max = 255) String marks,
        @NotNull @Positive @Max(1_000_000) Integer declared,
        @Size(max = 10) String packageCode,
        @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal weightKg,
        @PositiveOrZero @Digits(integer = 7, fraction = 3) BigDecimal volumeM3,
        @Size(max = 255) String goods,
        @Size(max = 150) String consignee,
        @PositiveOrZero Integer cages,
        @PositiveOrZero Integer pallets,
        @Size(max = 100) String location,
        @Size(max = 255) String locationNotes
) {
}
