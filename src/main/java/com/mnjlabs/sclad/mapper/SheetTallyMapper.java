package com.mnjlabs.sclad.mapper;

import com.mnjlabs.sclad.domain.Direction;
import com.mnjlabs.sclad.domain.SheetItem;
import com.mnjlabs.sclad.domain.SheetTally;
import com.mnjlabs.sclad.domain.TallyLine;
import com.mnjlabs.sclad.domain.TallyReport;
import com.mnjlabs.sclad.dto.request.SheetItemRequest;
import com.mnjlabs.sclad.dto.request.SheetTallyRequest;
import com.mnjlabs.sclad.dto.request.TallyLineRequest;
import com.mnjlabs.sclad.dto.request.TallyReportRequest;
import com.mnjlabs.sclad.dto.response.SheetProgress;
import com.mnjlabs.sclad.dto.response.SheetTallyResponse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class SheetTallyMapper {

    public SheetTally toEntity(SheetTallyRequest r) {
        SheetTally s = new SheetTally();
        s.setContainerNumber(trim(r.containerNumber()).toUpperCase(Locale.ROOT));
        s.setContainerLength(trim(r.containerLength()));
        s.setManifest(trim(r.manifest()));
        s.setInternalFile(trim(r.internalFile()));
        s.setAgentDeal(trim(r.agentDeal()));
        s.setVesselName(trim(r.vesselName()));
        s.setVoyage(trim(r.voyage()));
        s.setLoadingPort(trim(r.loadingPort()));
        s.setShipAgent(trim(r.shipAgent()));
        s.setMainForwarder(trim(r.mainForwarder()));
        s.setDeclaredSeal(trim(r.declaredSeal()));
        s.setDeclaredWeightKg(r.declaredWeightKg());
        s.setBarcode(trim(r.barcode()));
        s.setPrintedAt(r.printedAt());
        int line = 1;
        for (SheetItemRequest i : r.items()) {
            s.addItem(toItem(line++, i));
        }
        return s;
    }

    /** The tally report as far as the sheet already knows it: the header fields and one empty line per item. */
    public TallyReportRequest toReport(SheetTally s) {
        String vessel = Stream.of(s.getVesselName(), s.getVoyage()).filter(Objects::nonNull)
                .collect(Collectors.joining(" / "));
        // the package type stays empty: the sheet says only "GC" (general cargo), the clerk sees what it really is
        List<TallyLineRequest> lines = s.getItems().stream()
                .map(i -> new TallyLineRequest(i.getLineNo(), null, lineMarks(i), List.of(), null))
                .toList();
        return new TallyReportRequest(Direction.IMPORT, 1, 1, vessel, null, s.getContainerNumber(), null,
                reportSize(s.getContainerLength()), s.getMainForwarder(), null, s.getDeclaredSeal(), null, null,
                s.getManifest(), null, null, null, null, null, null, null, null, null, null, null, lines, List.of());
    }

    /** Null when the report was started by hand, without a sheet. */
    public SheetTallyResponse toResponse(TallyReport report) {
        SheetTally s = report.getSheet();
        if (s == null) {
            return null;
        }
        Map<Integer, Integer> counted = counted(report);
        return new SheetTallyResponse(s.getId(), s.getContainerNumber(), s.getContainerLength(), s.getManifest(),
                s.getInternalFile(), s.getAgentDeal(), s.getVesselName(), s.getVoyage(), s.getLoadingPort(),
                s.getShipAgent(), s.getMainForwarder(), s.getDeclaredSeal(), s.getDeclaredWeightKg(), s.getBarcode(),
                s.getPrintedAt(),
                s.getItems().stream().map(i -> new SheetTallyResponse.Item(i.getLineNo(), i.getItemRef(),
                        i.getForwarder(), i.getMarks(), i.getDeclared(), counted.getOrDefault(i.getLineNo(), 0),
                        i.getPackageCode(), i.getWeightKg(), i.getVolumeM3(), i.getGoods(), i.getConsignee(),
                        i.getCages(), i.getPallets(), i.getLocation(), i.getLocationNotes())).toList());
    }

    public SheetProgress toProgress(TallyReport report) {
        if (report.getSheet() == null) {
            return null;
        }
        List<SheetItem> items = report.getSheet().getItems();
        Map<Integer, Integer> counted = counted(report);
        Set<Integer> partial = report.getLines().stream().filter(TallyLine::isPartialDone).map(TallyLine::getLineNo)
                .collect(Collectors.toSet());
        Set<Integer> approved = report.getLines().stream().filter(TallyLine::isApproved).map(TallyLine::getLineNo)
                .collect(Collectors.toSet());
        return new SheetProgress(items.size(),
                (int) items.stream().filter(i -> partial.contains(i.getLineNo()) || approved.contains(i.getLineNo())
                        && counted.getOrDefault(i.getLineNo(), 0) == i.getDeclared()).count(),
                items.stream().mapToInt(SheetItem::getDeclared).sum(),
                items.stream().mapToInt(i -> counted.getOrDefault(i.getLineNo(), 0)).sum());
    }

    private static Map<Integer, Integer> counted(TallyReport report) {
        return report.getLines().stream().collect(Collectors.toMap(TallyLine::getLineNo, TallyLine::total));
    }

    private static SheetItem toItem(int lineNo, SheetItemRequest r) {
        SheetItem i = new SheetItem();
        i.setLineNo(lineNo);
        i.setItemRef(trim(r.itemRef()));
        i.setForwarder(trim(r.forwarder()));
        i.setMarks(trim(r.marks()));
        i.setDeclared(r.declared());
        i.setPackageCode(trim(r.packageCode()));
        i.setWeightKg(r.weightKg());
        i.setVolumeM3(r.volumeM3());
        i.setGoods(trim(r.goods()));
        i.setConsignee(trim(r.consignee()));
        i.setCages(r.cages());
        i.setPallets(r.pallets());
        i.setLocation(trim(r.location()));
        i.setLocationNotes(trim(r.locationNotes()));
        return i;
    }

    /** A report line without marks and counts would disappear from the form, so something always names it. */
    private static String lineMarks(SheetItem i) {
        return Stream.of(i.getMarks(), i.getConsignee(), i.getGoods(), i.getItemRef(), "#" + i.getLineNo())
                .filter(Objects::nonNull).findFirst().orElseThrow();
    }

    /** "40" on the sheet is "40'" in the report's list of sizes. */
    private static String reportSize(String length) {
        return length != null && length.matches("\\d{2}") ? length + "'" : length;
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
