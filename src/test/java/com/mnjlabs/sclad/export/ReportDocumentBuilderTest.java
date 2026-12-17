package com.mnjlabs.sclad.export;

import com.mnjlabs.sclad.config.TallyProperties;
import com.mnjlabs.sclad.domain.Direction;
import com.mnjlabs.sclad.domain.ReportStatus;
import com.mnjlabs.sclad.dto.response.TallyLineResponse;
import com.mnjlabs.sclad.dto.response.TallyRemarkResponse;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class ReportDocumentBuilderTest {

    private final ReportDocumentBuilder builder;

    ReportDocumentBuilderTest() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        builder = new ReportDocumentBuilder(messages,
                new TallyProperties(10, 40, "Asia/Jerusalem", 30, "ACME Terminals Ltd."),
                Clock.fixed(Instant.parse("2026-12-07T07:30:00Z"), ZoneId.of("Asia/Jerusalem")));
    }

    @Test
    void keepsThePaperLayoutForASmallReport() {
        ReportDocument d = builder.build(report(List.of(line(1, 15, 15, 10))), Locale.forLanguageTag("he"));

        assertThat(d.rtl()).isTrue();
        assertThat(d.title()).isEqualTo("דוח טאלי");
        assertThat(d.company()).isEqualTo("ACME Terminals Ltd.");
        ReportDocument.PackageTable sheet = d.table();
        assertThat(sheet.headers()).hasSize(3 + 10 + 2);   // no, type, marks + 10 counts + total, pallets
        assertThat(sheet.rows()).hasSize(15).allSatisfy(r -> assertThat(r).hasSameSizeAs(sheet.headers()));
        assertThat(sheet.rows().get(0)).startsWith("1", "CASE", "ACME/1", "15", "15", "10");
        assertThat(sheet.rows().get(1).get(0)).isEqualTo("2");
        assertThat(sheet.totalsRow()).hasSameSizeAs(sheet.headers()).endsWith("40", "3");
        assertThat(d.remarkRows()).hasSize(ReportDocumentBuilder.MIN_REMARK_ROWS);
        assertThat(d.footer()).contains("07/12/2026 09:30", "clerk1");
    }

    @Test
    void splitsLongLinesIntoLanesOnOnePageAndUsesTheRequestLanguage() throws java.io.IOException {
        List<Integer> many = Collections.nCopies(25, 15);
        ReportDocument d = builder.build(report(List.of(new TallyLineResponse(1, "PAL", null, many, 375, 25, 25))),
                Locale.ENGLISH);

        assertThat(d.rtl()).isFalse();
        ReportDocument.PackageTable t = d.table();
        assertThat(t.rows()).hasSize(15);                                // still the size of the paper form
        assertThat(t.rows().get(0)).startsWith("1", "PAL", "", "15").endsWith("15", "", "");
        assertThat(t.rows().get(1)).startsWith("", "", "", "15").endsWith("15", "", "");
        assertThat(t.rows().get(2)).containsExactly("", "", "", "15", "15", "15", "15", "15", "", "", "", "", "",
                "375", "25");                                            // the last lane carries the line total
        assertThat(t.rows().get(3).get(0)).isEqualTo("2");
        assertThat(t.lanes(0)).isEqualTo(3);
        assertThat(t.lanes(1)).isZero();
        assertThat(t.lanes(3)).isEqualTo(1);
        assertThat(new com.lowagie.text.pdf.PdfReader(new PdfReportExporter().export(d)).getNumberOfPages()).isEqualTo(1);
        assertThat(d.export()).isFalse();
        assertThat(d.header()).anySatisfy(f -> {
            assertThat(f.label()).isEqualTo("Unloading date");
            assertThat(f.value()).isEqualTo("05/12/2026");
        });
        assertThat(d.closing()).anySatisfy(f -> {
            assertThat(f.label()).isEqualTo("Cleaning done");
            assertThat(f.value()).isEqualTo("Yes");
        });
    }

    @Test
    void notesOfItemsArePrintedInTheQuantityRemarks() {
        var lines = List.of(new TallyLineResponse(1, "PAL", "A", List.of(1), 1, 1, 1, "one corner is wet", false, null, null, false, null, false),
                new TallyLineResponse(3, "PAL", "C", List.of(1), 1, 1, 1, "stands at gate 4", false, null, null, false, null, true));
        var remarks = List.of(new TallyRemarkResponse(1, "torn", "one is missing"));
        assertThat(ReportDocumentBuilder.withNotes(remarks, lines, "call the manager")).containsExactly(
                new TallyRemarkResponse(1, "torn", "one is missing; one corner is wet"),
                new TallyRemarkResponse(3, null, "stands at gate 4 (call the manager)"));
        assertThat(builder.build(report(lines), Locale.ENGLISH).remarkRows()).contains(List.of("3", "", "stands at gate 4 (closed with condition, contact the work manager)"));
    }

    @Test
    void filenameIsAsciiSafe() {
        TallyReportResponse r = report(List.of());
        assertThat(ReportExportService.filename(r, ExportFormat.PDF)).isEqualTo("tally-MSKU1234567-7.pdf");
        assertThat(ExportFormat.from(null)).isEqualTo(ExportFormat.PDF);
        assertThat(ExportFormat.from("docx")).isEqualTo(ExportFormat.DOCX);
    }

    private static TallyLineResponse line(int no, Integer... counts) {
        List<Integer> c = List.of(counts);
        return new TallyLineResponse(no, "CASE", "ACME/" + no, c, c.stream().mapToInt(Integer::intValue).sum(), c.size(), c.size());
    }

    private static TallyReportResponse report(List<TallyLineResponse> lines) {
        int total = lines.stream().mapToInt(TallyLineResponse::total).sum();
        int pallets = lines.stream().mapToInt(l -> l.pallets() == null ? 0 : l.pallets()).sum();
        return new TallyReportResponse(7L, Direction.IMPORT, ReportStatus.DRAFT, 1, 1, "MSC AURORA", "Dani",
                "MSKU1234567", "Yossi", "40'", "ACME", "Avi", "S-1", "S-2", "3", "M-77", "G-1",
                LocalDate.of(2026, 12, 5), LocalTime.of(8, 0), null, null, true, null, null, null, null, null,
                lines, List.of(new TallyRemarkResponse(1, "קרטון קרוע", null)), total, pallets,
                Instant.parse("2026-12-07T07:00:00Z"), Instant.parse("2026-12-07T07:20:00Z"), "clerk1", "clerk1", null, null);
    }

    @Test
    void theFirstLetterDecidesTheDirectionOfAValue() {
        assertThat(PdfReportExporter.startsRtl("2 קרטונים")).isTrue();
        assertThat(PdfReportExporter.startsRtl("40' HC")).isFalse();
        assertThat(PdfReportExporter.startsRtl("15/12/2026")).isFalse();
        assertThat(PdfReportExporter.startsRtl(null)).isFalse();
    }
}
