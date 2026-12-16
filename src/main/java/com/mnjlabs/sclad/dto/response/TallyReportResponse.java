package com.mnjlabs.sclad.dto.response;

import com.mnjlabs.sclad.domain.Direction;
import com.mnjlabs.sclad.domain.ReportStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record TallyReportResponse(
        Long id,
        Direction direction,
        ReportStatus status,
        Integer pageNumber,
        Integer pageCount,
        String vesselName,
        String workManager,
        String containerNumber,
        String storekeeperName,
        String containerSize,
        String customer,
        String forkliftOperators,
        String seal1,
        String seal2,
        String workers,
        String manifest,
        String gush,
        LocalDate unloadingDate,
        LocalTime startTime,
        LocalTime endTime,
        String signature,
        Boolean cleaningDone,
        String closedByName,
        LocalDate closedDate,
        Boolean hazmatLabelsRemoved,
        Boolean weighed,
        Boolean sorted,
        List<TallyLineResponse> lines,
        List<TallyRemarkResponse> remarks,
        int totalPackages,
        int totalPallets,
        Instant createdAt,
        Instant updatedAt,
        String createdBy,
        String updatedBy,
        SheetTallyResponse sheet,
        String closingNote
) {
}
