package com.mnjlabs.sclad.dto.response;

import com.mnjlabs.sclad.domain.Direction;
import com.mnjlabs.sclad.domain.ReportStatus;

import java.time.Instant;
import java.time.LocalDate;

public record TallyReportSummary(
        Long id,
        Direction direction,
        ReportStatus status,
        String containerNumber,
        String vesselName,
        String customer,
        LocalDate unloadingDate,
        Instant updatedAt,
        SheetProgress sheet
) {
}
