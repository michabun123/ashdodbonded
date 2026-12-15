package com.mnjlabs.sclad.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** The sheet with, for every item, the quantity counted so far in the tally report. */
public record SheetTallyResponse(
        Long id,
        String containerNumber,
        String containerLength,
        String manifest,
        String internalFile,
        String agentDeal,
        String vesselName,
        String voyage,
        String loadingPort,
        String shipAgent,
        String mainForwarder,
        String declaredSeal,
        BigDecimal declaredWeightKg,
        String barcode,
        LocalDateTime printedAt,
        List<Item> items
) {
    public record Item(
            int lineNo,
            String itemRef,
            String forwarder,
            String marks,
            int declared,
            int actual,
            String packageCode,
            BigDecimal weightKg,
            BigDecimal volumeM3,
            String goods,
            String consignee,
            Integer cages,
            Integer pallets,
            String location,
            String locationNotes
    ) {
    }
}
