package com.mnjlabs.sclad.export;

import com.mnjlabs.sclad.config.TallyProperties;
import com.mnjlabs.sclad.domain.Direction;
import com.mnjlabs.sclad.dto.response.TallyLineResponse;
import com.mnjlabs.sclad.dto.response.TallyRemarkResponse;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.service.PhotoService;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

/** Turns a report into a translated {@link ReportDocument} (labels from {@code messages_*.properties}). */
@Component
public class ReportDocumentBuilder {

    /** Same size as the paper form: 15 lines, 10 count columns, 7 remark rows on one A4 portrait page. */
    static final int MIN_ROWS = 15;
    static final int MIN_REMARK_ROWS = 7;
    private static final double ROW_POINTS = 18.5;
    static final int LOADS_PER_LANE = 10;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final MessageSource messages;
    private final TallyProperties props;
    private final Clock clock;

    public ReportDocumentBuilder(MessageSource messages, TallyProperties props, Clock clock) {
        this.messages = messages;
        this.props = props;
        this.clock = clock;
    }

    public ReportDocument build(TallyReportResponse r, Locale locale) {
        return build(r, List.of(), locale);
    }

    public ReportDocument build(TallyReportResponse r, List<PhotoService.Image> images, Locale locale) {
        Labels l = new Labels(messages, locale);
        boolean rtl = "he".equals(locale.getLanguage());

        String title = l.get("label.title");
        String status = l.get("label.status." + r.status().name()) + " #" + r.id();
        String page = r.pageNumber() == null ? ""
                : l.get("label.page") + " " + r.pageNumber() + (r.pageCount() == null ? "" : " / " + r.pageCount());

        List<ReportDocument.Field> header = List.of(
                field(l, "vesselName", r.vesselName()),
                field(l, "workManager", r.workManager()),
                field(l, "containerNumber", r.containerNumber()),
                field(l, "storekeeperName", r.storekeeperName()),
                field(l, "containerSize", r.containerSize()),
                field(l, "customer", r.customer()),
                field(l, "forkliftOperators", r.forkliftOperators()),
                field(l, "seal1", r.seal1()),
                field(l, "seal2", r.seal2()),
                field(l, "workers", r.workers()),
                field(l, "manifest", r.manifest()),
                field(l, "gush", r.gush()),
                field(l, "unloadingDate", date(r.unloadingDate())));

        List<TallyLineResponse> lines = r.lines() == null ? List.of() : r.lines();
        ReportDocument.PackageTable table = packageTable(l, lines, r.totalPackages(), r.totalPallets());

        List<List<String>> remarkRows = new ArrayList<>();
        List<TallyRemarkResponse> remarks = withNotes(r.remarks() == null ? List.of() : r.remarks(), lines, l.get("label.conditional"));
        remarks.forEach(x -> remarkRows.add(List.of(String.valueOf(x.lineNo()), nvl(x.damageRemark()), nvl(x.quantityRemark()))));
        // rows needed by long lines are taken from the empty remark rows, so the form stays on one page
        int minRemarks = Math.max(2, MIN_REMARK_ROWS - (table.rows().size() - MIN_ROWS) - rowsForLongMarks(lines));
        for (int no = 1; remarkRows.size() < minRemarks; no++) {
            int lineNo = no;
            if (remarks.stream().noneMatch(x -> x.lineNo() == lineNo)) {
                remarkRows.add(List.of(String.valueOf(no), "", ""));
            }
        }
        remarkRows.sort(Comparator.comparingInt(row -> Integer.parseInt(row.get(0))));

        List<ReportDocument.Field> closing = List.of(
                field(l, "startTime", time(r.startTime())),
                field(l, "endTime", time(r.endTime())),
                field(l, "signature", r.signature()),
                field(l, "cleaningDone", yesNo(l, r.cleaningDone())),
                field(l, "closedByName", r.closedByName()),
                field(l, "closedDate", date(r.closedDate())),
                field(l, "hazmatLabelsRemoved", yesNo(l, r.hazmatLabelsRemoved())),
                field(l, "weighed", yesNo(l, r.weighed())),
                field(l, "sorted", yesNo(l, r.sorted())));

        String by = Objects.requireNonNullElse(r.updatedBy(), Objects.requireNonNullElse(r.createdBy(), ""));
        String footer = l.get("label.generated", LocalDateTime.now(clock).format(STAMP), by);

        List<ReportDocument.Photo> photos = images.stream().map(img -> new ReportDocument.Photo(
                photoCaption(l, img, remarks), img.contentType(), img.data(), img.width(), img.height())).toList();

        return new ReportDocument(rtl, title, nvl(props.companyName()), r.direction() == Direction.EXPORT, status, page,
                header, l.get("label.packages"), table, l.get("label.remarks"),
                List.of(l.get("label.serial"), l.get("label.damageRemarks"), l.get("label.quantityRemarks")),
                remarkRows, l.get("label.closing"), closing, footer, l.get("label.photos"), photos);
    }

    /** The paper form has no column for the note of an item: it is printed in the quantity remark of the same line.
     *  An item closed with a condition also says so there. */
    static List<TallyRemarkResponse> withNotes(List<TallyRemarkResponse> remarks, List<TallyLineResponse> lines,
                                               String conditional) {
        List<TallyRemarkResponse> all = new ArrayList<>(remarks);
        lines.stream().filter(x -> x.note() != null && !x.note().isBlank()).forEach(x -> {
            String note = x.partial() ? x.note() + " (" + conditional + ")" : x.note();
            for (int i = 0; i < all.size(); i++) {
                TallyRemarkResponse old = all.get(i);
                if (old.lineNo() == x.lineNo()) {
                    String text = old.quantityRemark() == null ? note : old.quantityRemark() + "; " + note;
                    all.set(i, new TallyRemarkResponse(old.lineNo(), old.damageRemark(), text));
                    return;
                }
            }
            all.add(new TallyRemarkResponse(x.lineNo(), null, note));
        });
        return all;
    }

    /**
     * Ten count columns fit an A4 portrait page. A line with more loads goes on in the row below (a "lane" of ten),
     * the last lane carries the line total. All lines of the report stay together on one page as long as they fit.
     */
    private static ReportDocument.PackageTable packageTable(Labels l, List<TallyLineResponse> lines,
                                                            int totalPackages, int totalPallets) {
        List<String> headers = new ArrayList<>(List.of(l.get("label.lineNo"), l.get("label.packageType"), l.get("label.marks")));
        for (int i = 1; i <= LOADS_PER_LANE; i++) {
            headers.add(String.valueOf(i));
        }
        headers.add(l.get("label.total"));
        headers.add(l.get("label.pallets"));

        // numbered like the form: a gap between used lines stays an empty numbered row, the rest is filled up to 15 rows
        List<List<String>> rows = new ArrayList<>();
        int last = lines.stream().mapToInt(TallyLineResponse::lineNo).max().orElse(0);
        for (int no = 1; no <= last || rows.size() < MIN_ROWS; no++) {
            int lineNo = no;
            lines.stream().filter(x -> x.lineNo() == lineNo).findFirst().ifPresentOrElse(
                    x -> rows.addAll(lanes(x, headers.size())),
                    () -> rows.add(blankRow(String.valueOf(lineNo), headers.size())));
        }
        List<String> totals = blankRow(l.get("label.total"), headers.size());
        totals.set(totals.size() - 2, String.valueOf(totalPackages));
        totals.set(totals.size() - 1, String.valueOf(totalPallets));
        return new ReportDocument.PackageTable(List.copyOf(headers), rows, totals);
    }

    /** The extra height of lines with long marks (6 pt, about 32 letters in a text row), counted in table rows. */
    private static int rowsForLongMarks(List<TallyLineResponse> lines) {
        double points = lines.stream().map(TallyLineResponse::marks).filter(Objects::nonNull)
                .filter(m -> m.length() > ReportDocument.PackageTable.SMALL_MARKS_FROM)
                .mapToDouble(m -> Math.max(0, Math.ceil(m.length() / 28.0) * 7 + 4 - ROW_POINTS)).sum();
        return (int) Math.ceil(points / ROW_POINTS);
    }

    private static List<List<String>> lanes(TallyLineResponse line, int width) {
        List<Integer> counts = line.counts() == null ? List.of() : line.counts();
        int lanes = Math.max(1, (counts.size() + LOADS_PER_LANE - 1) / LOADS_PER_LANE);
        List<List<String>> rows = new ArrayList<>();
        for (int lane = 0; lane < lanes; lane++) {
            List<String> row = blankRow("", width);
            for (int i = 0; i < LOADS_PER_LANE && lane * LOADS_PER_LANE + i < counts.size(); i++) {
                row.set(3 + i, nvl(counts.get(lane * LOADS_PER_LANE + i)));
            }
            rows.add(row);
        }
        rows.get(0).set(0, String.valueOf(line.lineNo()));
        rows.get(0).set(1, nvl(line.packageType()));
        rows.get(0).set(2, nvl(line.marks()));
        rows.get(lanes - 1).set(width - 2, String.valueOf(line.total()));
        rows.get(lanes - 1).set(width - 1, nvl(line.pallets()));
        return rows;
    }

    private static List<String> blankRow(String first, int width) {
        List<String> row = new ArrayList<>(Collections.nCopies(width, ""));
        row.set(0, first);
        return row;
    }

    /** "Line 2 · torn carton": the photo's own caption, else the damage remark of the same line. */
    static String photoCaption(Labels l, PhotoService.Image img, List<TallyRemarkResponse> remarks) {
        String text = img.caption();
        if ((text == null || text.isBlank()) && img.lineNo() != null) {
            text = remarks.stream().filter(x -> x.lineNo() == img.lineNo() && x.damageRemark() != null)
                    .map(TallyRemarkResponse::damageRemark).findFirst().orElse(null);
        }
        String line = img.lineNo() == null ? "" : l.get("label.serial") + " " + img.lineNo();
        return Stream.of(line, text).filter(x -> x != null && !x.isBlank()).collect(java.util.stream.Collectors.joining(" · "));
    }

    private static ReportDocument.Field field(Labels l, String key, String value) {
        return new ReportDocument.Field(l.get("label." + key), nvl(value));
    }

    private static String yesNo(Labels l, Boolean b) {
        return b == null ? "" : l.get(b ? "label.yes" : "label.no");
    }

    private static String date(LocalDate d) {
        return d == null ? "" : d.format(DATE);
    }

    private static String time(LocalTime t) {
        return t == null ? "" : t.format(TIME);
    }

    private static String nvl(Object o) {
        return o == null ? "" : o.toString();
    }

    record Labels(MessageSource messages, Locale locale) {
        String get(String key, Object... args) {
            return messages.getMessage(key, args, key, locale);
        }
    }
}
