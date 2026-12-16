package com.mnjlabs.sclad.dto.response;

import java.time.Instant;
import java.util.List;

public record TallyLineResponse(
        int lineNo,
        String packageType,
        String marks,
        List<Integer> counts,
        int total,
        int loads,
        Integer pallets,
        String note,
        boolean approved,
        String approvedBy,
        Instant approvedAt,
        boolean issue,
        Integer labelsPrinted,
        boolean partial
) {
    public TallyLineResponse(int lineNo, String packageType, String marks, List<Integer> counts, int total, int loads,
                             Integer pallets) {
        this(lineNo, packageType, marks, counts, total, loads, pallets, null, false, null, null, false, null, false);
    }
}
