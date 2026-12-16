package com.mnjlabs.sclad.mapper;

import com.mnjlabs.sclad.domain.TallyLine;
import com.mnjlabs.sclad.domain.TallyRemark;
import com.mnjlabs.sclad.domain.TallyReport;
import com.mnjlabs.sclad.dto.request.TallyLineRequest;
import com.mnjlabs.sclad.dto.request.TallyRemarkRequest;
import com.mnjlabs.sclad.dto.request.TallyReportRequest;
import com.mnjlabs.sclad.dto.response.TallyLineResponse;
import com.mnjlabs.sclad.dto.response.TallyRemarkResponse;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.dto.response.TallyReportSummary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class TallyReportMapper {

    private final SheetTallyMapper sheets;

    public TallyReportMapper(SheetTallyMapper sheets) {
        this.sheets = sheets;
    }

    /** Copies every editable field of the request onto the entity (create and full update). */
    public void apply(TallyReportRequest req, TallyReport r) {
        r.setDirection(req.direction());
        r.setPageNumber(req.pageNumber());
        r.setPageCount(req.pageCount());
        r.setVesselName(trim(req.vesselName()));
        r.setWorkManager(trim(req.workManager()));
        r.setContainerNumber(trim(req.containerNumber()).toUpperCase());
        r.setStorekeeperName(trim(req.storekeeperName()));
        r.setContainerSize(trim(req.containerSize()));
        r.setCustomer(trim(req.customer()));
        r.setForkliftOperators(trim(req.forkliftOperators()));
        r.setSeal1(trim(req.seal1()));
        r.setSeal2(trim(req.seal2()));
        r.setWorkers(trim(req.workers()));
        r.setManifest(trim(req.manifest()));
        r.setGush(trim(req.gush()));
        r.setUnloadingDate(req.unloadingDate());
        r.setStartTime(req.startTime());
        r.setEndTime(req.endTime());
        r.setSignature(trim(req.signature()));
        r.setCleaningDone(req.cleaningDone());
        r.setClosedByName(trim(req.closedByName()));
        r.setClosedDate(req.closedDate());
        r.setHazmatLabelsRemoved(req.hazmatLabelsRemoved());
        r.setWeighed(req.weighed());
        r.setSorted(req.sorted());
        r.replaceLines(nullSafe(req.lines()).stream().map(this::toLine).toList());
        r.replaceRemarks(nullSafe(req.remarks()).stream().map(this::toRemark).toList());
    }

    public TallyReportResponse toResponse(TallyReport r) {
        List<TallyLineResponse> lines = r.getLines().stream().map(this::toLineResponse).toList();
        return new TallyReportResponse(
                r.getId(), r.getDirection(), r.getStatus(), r.getPageNumber(), r.getPageCount(),
                r.getVesselName(), r.getWorkManager(), r.getContainerNumber(), r.getStorekeeperName(),
                r.getContainerSize(), r.getCustomer(), r.getForkliftOperators(), r.getSeal1(), r.getSeal2(),
                r.getWorkers(), r.getManifest(), r.getGush(), r.getUnloadingDate(),
                r.getStartTime(), r.getEndTime(), r.getSignature(), r.getCleaningDone(),
                r.getClosedByName(), r.getClosedDate(), r.getHazmatLabelsRemoved(), r.getWeighed(), r.getSorted(),
                lines,
                r.getRemarks().stream()
                        .map(m -> new TallyRemarkResponse(m.getLineNo(), m.getDamageRemark(), m.getQuantityRemark()))
                        .toList(),
                lines.stream().mapToInt(TallyLineResponse::total).sum(),
                r.getLines().stream().map(TallyLine::getPallets).filter(Objects::nonNull).mapToInt(Integer::intValue).sum(),
                r.getCreatedAt(), r.getUpdatedAt(), r.getCreatedBy(), r.getUpdatedBy(),
                sheets.toResponse(r), r.getClosingNote());
    }

    public TallyReportSummary toSummary(TallyReport r) {
        return new TallyReportSummary(r.getId(), r.getDirection(), r.getStatus(), r.getContainerNumber(),
                r.getVesselName(), r.getCustomer(), r.getUnloadingDate(), r.getUpdatedAt(),
                sheets.toProgress(r));
    }

    private TallyLine toLine(TallyLineRequest req) {
        TallyLine l = new TallyLine();
        l.setLineNo(req.lineNo());
        l.setPackageType(req.packageType() == null ? null : req.packageType().strip().toUpperCase());
        l.setMarks(trim(req.marks()));
        l.setCounts(req.counts());
        l.setPallets(req.pallets());
        l.setNote(trim(req.note()));
        l.setApproved(Boolean.TRUE.equals(req.approved()));
        l.setIssue(Boolean.TRUE.equals(req.issue()));
        l.setLabelsPrinted(req.labelsPrinted());
        l.setPartialDone(Boolean.TRUE.equals(req.partial()));
        return l;
    }

    private TallyRemark toRemark(TallyRemarkRequest req) {
        TallyRemark m = new TallyRemark();
        m.setLineNo(req.lineNo());
        m.setDamageRemark(trim(req.damageRemark()));
        m.setQuantityRemark(trim(req.quantityRemark()));
        return m;
    }

    private TallyLineResponse toLineResponse(TallyLine l) {
        return new TallyLineResponse(l.getLineNo(), l.getPackageType(), l.getMarks(), l.getCounts(), l.total(),
                l.loads(), l.getPallets(), l.getNote(), l.isApproved(), l.getApprovedBy(), l.getApprovedAt(),
                l.isIssue(), l.getLabelsPrinted(), l.isPartialDone());
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String trim(String s) {
        if (s == null) return null;
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }
}
