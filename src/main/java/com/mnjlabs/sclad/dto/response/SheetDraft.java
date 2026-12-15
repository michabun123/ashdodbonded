package com.mnjlabs.sclad.dto.response;

import java.math.BigDecimal;
import java.util.List;

/** What was read from the paper. Not saved and not complete by definition: anything unreadable is null. */
public record SheetDraft(
        String containerNumber, String containerLength, String manifest, String internalFile, String agentDeal,
        String vesselName, String voyage, String loadingPort, String shipAgent, String mainForwarder,
        String declaredSeal, BigDecimal declaredWeightKg, String barcode, String printedAt, List<Item> items) {

    public record Item(
            String itemRef, String forwarder, String marks, Integer declared, String packageCode,
            BigDecimal weightKg, BigDecimal volumeM3, String goods, String consignee,
            Integer cages, Integer pallets, String location, String locationNotes) {
    }
}
