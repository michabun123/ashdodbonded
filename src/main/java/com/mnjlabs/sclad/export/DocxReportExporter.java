package com.mnjlabs.sclad.export;

import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowAlign;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

/**
 * Editable Word (.docx) version of the report, A4 portrait, laid out like the paper form. For Hebrew, paragraphs and tables are marked
 * right-to-left (w:bidi / w:bidiVisual / w:rtl) and sizes are also set for complex scripts (w:szCs / w:bCs),
 * otherwise Word ignores them for Hebrew text.
 */
@Component
public class DocxReportExporter implements ReportExporter {

    private static final String FONT = "Arial";
    private static final String HEAD_BG = "E6E6E6";
    /** Points the numbered rows may use before the form needs a second page. */
    private static final float LINES_HEIGHT = 325;
    private static final String MUTED = "5F6368";
    private static final String OTHER = "A0A0A0";   // the direction that was not chosen
    private static final double PHOTO_W = 240;   // points
    private static final double PHOTO_H = 180;

    @Override
    public ExportFormat format() {
        return ExportFormat.DOCX;
    }

    @Override
    public byte[] export(ReportDocument d) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            pageSetup(doc, d.rtl());

            titleBlock(doc, d);
            headerBox(doc, d);
            spacer(doc, d);
            linesTable(doc, d);
            spacer(doc, d);
            remarksTable(doc, d);
            spacer(doc, d);
            closingGrid(doc, d);
            XWPFParagraph footer = paragraph(doc, d);
            footer.setSpacingAfter(0);
            run(footer, d, d.footer(), 7, false, MUTED);
            if (!d.photos().isEmpty()) {
                XWPFParagraph h = paragraph(doc, d);
                h.setPageBreak(true);
                run(h, d, d.photosTitle() + " (" + d.photos().size() + ")", 12, true, null);
                photoGrid(doc, d);
            }

            doc.write(out);
            return out.toByteArray();
        } catch (IOException | InvalidFormatException e) {
            throw new IllegalStateException("DOCX export failed", e);
        }
    }

    /** Two photos per row (about 8.5 × 6.3 cm each), caption underneath. */
    private void photoGrid(XWPFDocument doc, ReportDocument d) throws IOException, InvalidFormatException {
        List<ReportDocument.Photo> photos = d.photos();
        int rows = (photos.size() + 1) / 2;
        XWPFTable t = table(doc, d, rows, 2);
        for (int i = 0; i < photos.size(); i++) {
            ReportDocument.Photo photo = photos.get(i);
            XWPFTableCell cell = t.getRow(i / 2).getCell(i % 2);
            XWPFParagraph p = cell.getParagraphs().get(0);
            p.setAlignment(ParagraphAlignment.CENTER);
            p.setSpacingAfter(40);
            double scale = Math.min(PHOTO_W / photo.width(), PHOTO_H / photo.height());
            p.createRun().addPicture(new ByteArrayInputStream(photo.data()),
                    photo.png() ? Document.PICTURE_TYPE_PNG : Document.PICTURE_TYPE_JPEG, "photo-" + (i + 1),
                    Units.toEMU(photo.width() * scale), Units.toEMU(photo.height() * scale));
            XWPFParagraph caption = cell.addParagraph();
            caption.setAlignment(ParagraphAlignment.CENTER);
            caption.setSpacingAfter(0);
            if (d.rtl()) {
                bidi(caption);
            }
            run(caption, d, photo.caption(), 8, false, MUTED);
        }
        widths(t, 2, i -> 1.0);
    }

    // ------------------------------------------------------------------ blocks

    private void titleBlock(XWPFDocument doc, ReportDocument d) {
        XWPFParagraph info = paragraph(doc, d);
        info.setSpacingAfter(0);
        run(info, d, d.title() + "   ·   " + d.status() + "   ·   " + d.page(), 9, false, null);

        latin(centered(doc), "TALLY REPORT", 17, true).setUnderline(UnderlinePatterns.SINGLE);
        XWPFParagraph direction = centered(doc);
        direction(direction, "IMPORT", !d.export());
        latin(direction, "  /  ", 9, false).setColor(OTHER);
        direction(direction, "EXPORT", d.export());
        if (!d.company().isBlank()) {
            latin(centered(doc), d.company(), 13, true);
        }
    }

    private static XWPFParagraph centered(XWPFDocument doc) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setSpacingAfter(20);
        return p;
    }

    /** The English headings of the form: left to right in every language. */
    private static XWPFRun latin(XWPFParagraph p, String text, int size, boolean bold) {
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setFontFamily(FONT);
        r.setFontSize(size);
        r.setBold(bold);
        return r;
    }

    private static void direction(XWPFParagraph p, String text, boolean chosen) {
        XWPFRun r = latin(p, text, chosen ? 10 : 9, chosen);
        if (chosen) {
            r.setUnderline(UnderlinePatterns.SINGLE);
        } else {
            r.setColor(OTHER);
        }
    }

    /** Five rows as on paper; vessel and container take the space of two fields. */
    private void headerBox(XWPFDocument doc, ReportDocument d) {
        double[] w = {1.25, 1.55, 0.85, 1.75, 1.35, 2.5};
        XWPFTable t = table(doc, d, 5, 6);
        widths(t, 6, i -> w[i]);
        int field = 0;
        for (int r = 0; r < 5; r++) {
            XWPFTableRow row = t.getRow(r);
            height(row);
            if (r < 2) {
                span(row, 1, 3, (w[1] + w[2] + w[3]) / Arrays.stream(w).sum());
            }
            for (int c = 0; c < row.getTableCells().size(); c += 2) {
                field(row, c, d, d.header().get(field++));
            }
        }
    }

    private void closingGrid(XWPFDocument doc, ReportDocument d) {
        double[] w = {1.75, 1.2, 1.3, 1.9, 0.9, 1.8};
        XWPFTable t = table(doc, d, 3, 6);
        widths(t, 6, i -> w[i]);
        for (int i = 0; i < d.closing().size(); i++) {
            height(t.getRow(i / 3));
            field(t.getRow(i / 3), i % 3 * 2, d, d.closing().get(i));
        }
    }

    private static void field(XWPFTableRow row, int cell, ReportDocument d, ReportDocument.Field f) {
        text(row.getCell(cell), d, f.label(), 8, false, MUTED, null);
        text(row.getCell(cell + 1), d, f.value(), 9, true, null, null);
    }

    private void linesTable(XWPFDocument doc, ReportDocument d) {
        ReportDocument.PackageTable table = d.table();
        int cols = table.headers().size();
        int totalCol = cols - 2;
        double[] w = new double[cols];
        Arrays.fill(w, 2.7);
        w[0] = 3.6;
        w[1] = 5;
        w[2] = 12.2;
        w[totalCol] = 4.4;
        w[cols - 1] = 7;
        double sum = Arrays.stream(w).sum();
        XWPFTable t = formTable(doc, table.rows().size() + 3, cols);
        widths(t, cols, i -> w[i]);

        // two header rows: "package count" over the count columns, the other titles merged downwards
        XWPFTableRow top = t.getRow(0);
        XWPFTableRow sub = t.getRow(1);
        for (int c = 0; c < cols; c++) {
            if (c >= 3 && c <= totalCol) {
                head(sub.getCell(c), d, table.headers().get(c));
            } else {
                head(top.getCell(c), d, table.headers().get(c));
                head(sub.getCell(c), d, "");
                merge(top.getCell(c), STMerge.RESTART);
                merge(sub.getCell(c), STMerge.CONTINUE);
            }
        }
        head(top.getCell(3), d, d.packagesTitle());
        span(top, 3, totalCol - 2, Arrays.stream(w, 3, totalCol + 1).sum() / sum);
        top.setRepeatHeader(true);
        sub.setRepeatHeader(true);

        for (int r = 0; r < table.rows().size(); r++) {
            XWPFTableRow row = t.getRow(r + 2);
            height(row, Math.round(20 * table.rowHeight(17.5f, LINES_HEIGHT)));
            int lanes = table.lanes(r);
            for (int c = 0; c < cols; c++) {
                XWPFParagraph p = text(row.getCell(c), d, table.rows().get(r).get(c), c == 2 && table.smallMarks(r) ? 6 : 8, c == totalCol, null, null);
                if (c != 2) {
                    p.setAlignment(ParagraphAlignment.CENTER);
                }
                if (c < 3 && lanes != 1) {
                    merge(row.getCell(c), lanes == 0 ? STMerge.CONTINUE : STMerge.RESTART);
                }
            }
        }
        XWPFTableRow totals = t.getRow(table.rows().size() + 2);
        text(totals.getCell(0), d, table.totalsRow().get(0), 11, true, null, null)
                .setAlignment(d.rtl() ? ParagraphAlignment.START : ParagraphAlignment.END);      // next to the totals
        for (int c = totalCol; c < cols; c++) {
            text(totals.getCell(c), d, table.totalsRow().get(c), 10, true, null, null).setAlignment(ParagraphAlignment.CENTER);
        }
        span(totals, 0, totalCol, Arrays.stream(w, 0, totalCol).sum() / sum);
    }

    private static void head(XWPFTableCell cell, ReportDocument d, String text) {
        text(cell, d, text, 8, true, null, HEAD_BG).setAlignment(ParagraphAlignment.CENTER);
    }

    private void remarksTable(XWPFDocument doc, ReportDocument d) {
        XWPFTable t = formTable(doc, d.remarkRows().size() + 1, 3);
        for (int c = 0; c < 3; c++) {
            head(t.getRow(0).getCell(c), d, d.remarkHeaders().get(c));
        }
        t.getRow(0).setRepeatHeader(true);
        for (int r = 0; r < d.remarkRows().size(); r++) {
            height(t.getRow(r + 1));
            for (int c = 0; c < 3; c++) {
                XWPFParagraph p = text(t.getRow(r + 1).getCell(c), d, d.remarkRows().get(r).get(c), 8, false, null, null);
                if (c == 0) {
                    p.setAlignment(ParagraphAlignment.CENTER);
                }
            }
        }
        widths(t, 3, i -> i == 0 ? 1.6 : i == 1 ? 12.6 : 6.0);
    }

    private void spacer(XWPFDocument doc, ReportDocument d) {
        XWPFParagraph p = paragraph(doc, d);
        p.setSpacingAfter(0);
        run(p, d, " ", 4, false, null);
    }

    // ------------------------------------------------------------------ helpers

    private static void pageSetup(XWPFDocument doc, boolean rtl) {
        CTSectPr sect = doc.getDocument().getBody().isSetSectPr()
                ? doc.getDocument().getBody().getSectPr() : doc.getDocument().getBody().addNewSectPr();
        CTPageSz size = sect.isSetPgSz() ? sect.getPgSz() : sect.addNewPgSz();
        size.setOrient(STPageOrientation.PORTRAIT);
        size.setW(BigInteger.valueOf(11906));
        size.setH(BigInteger.valueOf(16838));
        CTPageMar margin = sect.isSetPgMar() ? sect.getPgMar() : sect.addNewPgMar();
        BigInteger m = BigInteger.valueOf(567);   // 1 cm
        margin.setTop(m);
        margin.setBottom(m);
        margin.setLeft(m);
        margin.setRight(m);
        if (rtl && !sect.isSetBidi()) {
            sect.addNewBidi();
        }
    }

    private static XWPFParagraph paragraph(XWPFDocument doc, ReportDocument d) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingAfter(60);
        if (d.rtl()) {
            bidi(p);
        }
        return p;
    }

    private static void bidi(XWPFParagraph p) {
        CTPPr ppr = p.getCTP().isSetPPr() ? p.getCTP().getPPr() : p.getCTP().addNewPPr();
        if (!ppr.isSetBidi()) {
            ppr.addNewBidi();
        }
    }

    private static XWPFRun run(XWPFParagraph p, ReportDocument d, String text, int size, boolean bold, String color) {
        return run(p, d.rtl(), text, size, bold, color);
    }

    private static XWPFRun run(XWPFParagraph p, boolean rtl, String text, int size, boolean bold, String color) {
        XWPFRun r = p.createRun();
        r.setText(text == null ? "" : text);
        r.setFontFamily(FONT);
        r.setFontFamily(FONT, XWPFRun.FontCharRange.cs);
        r.setFontSize(size);
        r.setBold(bold);
        if (color != null) {
            r.setColor(color);
        }
        CTR ctr = r.getCTR();
        CTRPr rpr = ctr.isSetRPr() ? ctr.getRPr() : ctr.addNewRPr();
        rpr.addNewSzCs().setVal(BigInteger.valueOf(size * 2L));
        if (bold) {
            rpr.addNewBCs();
        }
        if (rtl) {
            rpr.addNewRtl();
        }
        return r;
    }

    /** Room to write by hand (0.62 cm) and no row cut in half by a page break. */
    private static void height(XWPFTableRow row) {
        height(row, 350);
    }

    private static void height(XWPFTableRow row, int twips) {
        row.setHeight(twips);
        row.setHeightRule(TableRowHeightRule.AT_LEAST);
        row.setCantSplitRow(true);
    }

    /** Merges {@code count} cells of a row into the first one; {@code share} is its part of the table width. */
    private static void span(XWPFTableRow row, int first, int count, double share) {
        for (int i = first + count - 1; i > first; i--) {
            row.removeCell(i);
        }
        XWPFTableCell cell = row.getCell(first);
        cell.setWidth(String.format(java.util.Locale.ROOT, "%.2f%%", 100 * share));
        cell.getCTTc().getTcPr().addNewGridSpan().setVal(BigInteger.valueOf(count));
    }

    private static void merge(XWPFTableCell cell, STMerge.Enum how) {
        cell.getCTTc().getTcPr().addNewVMerge().setVal(how);
    }

    /** Right-to-left for Hebrew. */
    private static XWPFTable table(XWPFDocument doc, ReportDocument d, int rows, int cols) {
        XWPFTable t = formTable(doc, rows, cols);
        if (d.rtl()) {
            CTTblPr pr = t.getCTTbl().getTblPr() != null ? t.getCTTbl().getTblPr() : t.getCTTbl().addNewTblPr();
            if (!pr.isSetBidiVisual()) {
                pr.addNewBidiVisual();
            }
        }
        return t;
    }

    /** The numbered tables run left to right in every language, as on the Hebrew paper form. */
    private static XWPFTable formTable(XWPFDocument doc, int rows, int cols) {
        XWPFTable t = doc.createTable(rows, cols);
        t.setWidth("100%");
        t.setTableAlignment(TableRowAlign.CENTER);
        t.setCellMargins(10, 40, 10, 40);
        String grid = "333333";
        t.setInsideHBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        t.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        t.setTopBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        t.setBottomBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        t.setLeftBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        t.setRightBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, grid);
        return t;
    }

    private static XWPFParagraph text(XWPFTableCell cell, ReportDocument d, String text, int size, boolean bold,
                                      String color, String background) {
        XWPFParagraph p = cell.getParagraphs().get(0);
        p.setSpacingAfter(0);
        boolean rtlText = text != null && (d.rtl() ? PdfReportExporter.hasRtlLetters(text) : PdfReportExporter.startsRtl(text));
        if (rtlText) {
            bidi(p);
        }
        if (rtlText != d.rtl()) {
            p.setAlignment(ParagraphAlignment.END);   // a value in the other direction stays on the side of its column
        }
        run(p, rtlText, text, size, bold, color);
        if (background != null) {
            cell.setColor(background);
        }
        cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
        return p;
    }

    /** Relative column weights → percentage widths on every cell (Word honours per-cell widths). */
    private static void widths(XWPFTable t, int cols, java.util.function.IntToDoubleFunction weight) {
        double sum = 0;
        for (int i = 0; i < cols; i++) {
            sum += weight.applyAsDouble(i);
        }
        for (XWPFTableRow row : t.getRows()) {
            for (int i = 0; i < cols && i < row.getTableCells().size(); i++) {
                row.getCell(i).setWidth(String.format(java.util.Locale.ROOT, "%.2f%%", 100 * weight.applyAsDouble(i) / sum));
            }
        }
    }
}
