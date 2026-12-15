package com.mnjlabs.sclad.export;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.Paragraph;
import com.lowagie.text.PageSize;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

/**
 * A4 portrait PDF laid out like the paper TALLY REPORT form, lines with more than ten loads take several rows. Hebrew runs right-to-left through
 * {@link PdfWriter#RUN_DIRECTION_RTL}; English and Russian use LTR with bidi so Hebrew values still read correctly.
 * DejaVu Sans (from the jasperreports-fonts jar) covers Hebrew, Cyrillic and Latin and is embedded.
 */
@Component
public class PdfReportExporter implements ReportExporter {

    private static final Logger log = LoggerFactory.getLogger(PdfReportExporter.class);
    private static final String FONT_DIR = "/net/sf/jasperreports/fonts/dejavu/";

    private static final Color HEAD_BG = new Color(0xe6, 0xe6, 0xe6);
    /** Points the numbered rows may use before the form needs a second page. */
    private static final float LINES_HEIGHT = 365;
    private static final Color GRID = new Color(0x33, 0x33, 0x33);
    private static final Color MUTED = new Color(0x5f, 0x63, 0x68);
    private static final float PHOTO_W = 250;
    private static final float PHOTO_H = 190;

    private final BaseFont regular;
    private final BaseFont bold;

    public PdfReportExporter() {
        this.regular = loadFont("DejaVuSans.ttf");
        this.bold = loadFont("DejaVuSans-Bold.ttf");
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.PDF;
    }

    @Override
    public byte[] export(ReportDocument d) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document pdf = new Document(PageSize.A4, 28, 28, 22, 20);
        try {
            PdfWriter writer = PdfWriter.getInstance(pdf, out);
            writer.setRunDirection(dir(d));
            pdf.addTitle(d.title() + " " + d.status());
            pdf.addCreator("sclad");
            pdf.open();
            pdf.add(titleBlock(d));
            pdf.add(headerBox(d));
            pdf.add(linesTable(d));
            pdf.add(remarksTable(d));
            pdf.add(closingGrid(d));
            pdf.add(footer(d));
            if (!d.photos().isEmpty()) {
                pdf.newPage();
                pdf.add(sectionTitle(d, d.photosTitle() + " (" + d.photos().size() + ")"));
                pdf.add(photoGrid(d));
            }
            pdf.close();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("PDF export failed", e);
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ blocks

    /** TALLY REPORT, IMPORT / EXPORT (the report's direction in bold) and the company, as printed on the paper form. */
    private PdfPTable titleBlock(ReportDocument d) {
        PdfPTable t = table(d, new float[]{1.2f, 3, 1.2f});
        Font small = new Font(regular, 8.5f);
        t.addCell(cell(d, d.title(), new Font(bold, 9.5f), null));
        PdfPCell title = cell(d, "TALLY REPORT", new Font(bold, 17, Font.UNDERLINE), null);
        title.setHorizontalAlignment(Element.ALIGN_CENTER);
        t.addCell(title);
        PdfPCell pageCell = cell(d, d.page(), small, null);
        pageCell.setHorizontalAlignment(Element.ALIGN_RIGHT);         // the trailing side: mirrored in a right-to-left cell
        t.addCell(pageCell);

        t.addCell(cell(d, d.status(), small, null));
        Font chosen = new Font(bold, 10, Font.UNDERLINE);
        Font other = new Font(regular, 9, Font.NORMAL, new Color(0xa0, 0xa0, 0xa0));
        Phrase direction = new Phrase();
        direction.add(new Chunk("IMPORT", d.export() ? other : chosen));
        direction.add(new Chunk("  /  ", other));
        direction.add(new Chunk("EXPORT", d.export() ? chosen : other));
        PdfPCell dirCell = new PdfPCell(direction);
        dirCell.setRunDirection(PdfWriter.RUN_DIRECTION_LTR);
        dirCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        dirCell.setBorder(Rectangle.NO_BORDER);
        t.addCell(dirCell);
        t.addCell(cell(d, "", small, null));

        if (!d.company().isBlank()) {
            PdfPCell company = cell(d, d.company(), new Font(bold, 13), null);
            company.setColspan(3);
            company.setHorizontalAlignment(Element.ALIGN_CENTER);
            t.addCell(company);
        }
        t.setSpacingAfter(4);
        return t;
    }

    /** Five rows as on paper; vessel and container (the first field of rows 1 and 2) take the space of two fields. */
    private PdfPTable headerBox(ReportDocument d) {
        PdfPTable t = table(d, new float[]{1.25f, 1.55f, 0.85f, 1.75f, 1.35f, 2.5f});
        for (int i = 0; i < d.header().size(); i++) {
            PdfPCell value = fieldCells(d, t, d.header().get(i));
            if (i == 0 || i == 2) {
                value.setColspan(3);
            }
            t.addCell(value);
        }
        PdfPTable box = new PdfPTable(1);
        box.setWidthPercentage(100);
        PdfPCell frame = new PdfPCell(t);
        frame.setPadding(4);
        frame.setBorderWidth(1.2f);
        box.addCell(frame);
        box.setSpacingAfter(7);
        return box;
    }

    /** Adds the label and returns the value cell: text on a line, like a form filled by hand. */
    private PdfPCell fieldCells(ReportDocument d, PdfPTable t, ReportDocument.Field f) {
        t.addCell(cell(d, f.label(), new Font(regular, 8, Font.NORMAL, MUTED), null));
        PdfPCell value = bordered(cell(d, f.value(), new Font(bold, 9), null));
        value.setBorder(Rectangle.BOTTOM);
        value.setMinimumHeight(18.5f);
        return value;
    }

    private PdfPTable linesTable(ReportDocument d) {
        ReportDocument.PackageTable table = d.table();
        int cols = table.headers().size();
        int totalCol = cols - 2;
        float[] widths = new float[cols];
        Arrays.fill(widths, 2.7f);
        widths[0] = 3.4f;
        widths[1] = 5;
        widths[2] = 12.6f;
        widths[totalCol] = 4.2f;
        widths[cols - 1] = 7;
        PdfPTable t = formTable(widths);
        Font head = new Font(bold, 7.5f);
        Font body = new Font(regular, 8.5f);
        Font strong = new Font(bold, 8.5f);
        Font small = new Font(regular, 6);

        for (int i = 0; i < 3; i++) {
            t.addCell(head(d, table.headers().get(i), head, 1, 2));
        }
        t.addCell(head(d, d.packagesTitle(), head, totalCol - 2, 1));
        t.addCell(head(d, table.headers().get(cols - 1), head, 1, 2));
        for (int i = 3; i <= totalCol; i++) {
            t.addCell(head(d, table.headers().get(i), head, 1, 1));
        }
        t.setHeaderRows(2);
        float height = table.rowHeight(18.5f, LINES_HEIGHT);
        for (int r = 0; r < table.rows().size(); r++) {
            List<String> row = table.rows().get(r);
            int lanes = table.lanes(r);
            for (int i = lanes == 0 ? 3 : 0; i < cols; i++) {             // a follow-up lane: cells 0-2 come from above
                PdfPCell c = bordered(cell(d, row.get(i), i == totalCol ? strong : i == 2 && table.smallMarks(r) ? small : body, null));
                c.setPadding(2);
                c.setMinimumHeight(height);
                if (i < 3) {
                    c.setRowspan(lanes);
                }
                if (i != 2) {
                    c.setHorizontalAlignment(Element.ALIGN_CENTER);
                }
                t.addCell(c);
            }
        }
        PdfPCell label = bordered(cell(d, table.totalsRow().get(0), new Font(bold, 11), null));
        label.setColspan(totalCol);
        label.setHorizontalAlignment(d.rtl() ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);   // next to the totals
        t.addCell(label);
        for (int i = totalCol; i < cols; i++) {
            PdfPCell c = bordered(cell(d, table.totalsRow().get(i), new Font(bold, 10), null));
            c.setHorizontalAlignment(Element.ALIGN_CENTER);
            t.addCell(c);
        }
        t.setSpacingAfter(7);
        return t;
    }

    private static PdfPCell head(ReportDocument d, String text, Font font, int colspan, int rowspan) {
        PdfPCell c = bordered(cell(d, text, font, HEAD_BG));
        c.setPadding(2);
        c.setPaddingBottom(4);
        c.setColspan(colspan);
        c.setRowspan(rowspan);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        return c;
    }

    private PdfPTable remarksTable(ReportDocument d) {
        PdfPTable t = formTable(new float[]{1.2f, 13, 6});
        Font body = new Font(regular, 8.5f);
        d.remarkHeaders().forEach(h -> t.addCell(head(d, h, new Font(bold, 8), 1, 1)));
        t.setHeaderRows(1);
        for (List<String> row : d.remarkRows()) {
            for (int i = 0; i < row.size(); i++) {
                PdfPCell c = bordered(cell(d, row.get(i), body, null));
                c.setPadding(2);
                c.setMinimumHeight(18.5f);
                if (i == 0) {
                    c.setHorizontalAlignment(Element.ALIGN_CENTER);
                }
                t.addCell(c);
            }
        }
        t.setSpacingAfter(7);
        return t;
    }

    /** Start / end / signature, cleaning / closed by / date, hazmat / weighing / sorting. */
    private PdfPTable closingGrid(ReportDocument d) {
        PdfPTable t = table(d, new float[]{1.75f, 1.2f, 1.3f, 1.9f, 0.9f, 1.8f});
        d.closing().forEach(f -> t.addCell(fieldCells(d, t, f)));
        return t;
    }

    /** Two photos per row, each scaled to fit its cell, caption underneath. */
    private PdfPTable photoGrid(ReportDocument d) throws IOException {
        PdfPTable t = table(d, new float[]{1, 1});
        Font captionFont = new Font(regular, 8.5f, Font.NORMAL, MUTED);
        for (ReportDocument.Photo photo : d.photos()) {
            Image img = Image.getInstance(photo.data());
            img.scaleToFit(PHOTO_W, PHOTO_H);
            img.setAlignment(Image.MIDDLE);
            PdfPCell c = new PdfPCell();
            c.setRunDirection(dir(d));
            c.setBorder(Rectangle.BOX);
            c.setBorderColor(GRID);
            c.setBorderWidth(0.5f);
            c.setPadding(5);
            c.setFixedHeight(PHOTO_H + 34);
            c.addElement(img);
            Paragraph caption = new Paragraph(photo.caption(), captionFont);
            caption.setAlignment(Element.ALIGN_CENTER);
            caption.setSpacingBefore(3);
            c.addElement(caption);
            t.addCell(c);
        }
        int rest = d.photos().size() % 2;
        for (int i = 0; i < rest; i++) {
            PdfPCell empty = new PdfPCell();
            empty.setBorder(Rectangle.NO_BORDER);
            t.addCell(empty);
        }
        return t;
    }

    private PdfPTable sectionTitle(ReportDocument d, String text) {
        PdfPTable t = table(d, new float[]{1});
        PdfPCell c = cell(d, text, new Font(bold, 11), null);
        c.setPaddingTop(6);
        c.setPaddingBottom(2);
        t.addCell(c);
        return t;
    }

    private PdfPTable footer(ReportDocument d) {
        PdfPTable t = table(d, new float[]{1});
        t.addCell(cell(d, d.footer(), new Font(regular, 7.5f, Font.NORMAL, MUTED), null));
        t.setSpacingBefore(4);
        return t;
    }

    // ------------------------------------------------------------------ helpers

    private static int dir(ReportDocument d) {
        return d.rtl() ? PdfWriter.RUN_DIRECTION_RTL : PdfWriter.RUN_DIRECTION_LTR;
    }

    /** Widths are given in reading order; OpenPDF lays them out left-to-right even for RTL tables, so mirror them. */
    private static PdfPTable table(ReportDocument d, float[] widths) {
        float[] w = widths.clone();
        if (d.rtl()) {
            for (int i = 0, j = w.length - 1; i < j; i++, j--) {
                float tmp = w[i];
                w[i] = w[j];
                w[j] = tmp;
            }
        }
        PdfPTable t = new PdfPTable(w);
        t.setWidthPercentage(100);
        t.setRunDirection(dir(d));
        t.setSplitLate(false);
        return t;
    }

    /** The numbered tables run left to right in every language, as on the Hebrew paper form (line number on the left). */
    private static PdfPTable formTable(float[] widths) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        t.setRunDirection(PdfWriter.RUN_DIRECTION_LTR);
        t.setSplitLate(false);
        return t;
    }

    private static PdfPCell cell(ReportDocument d, String text, Font font, Color background) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, font));
        c.setRunDirection(dir(d));
        if (d.rtl() && text != null && !text.isEmpty() && !hasRtlLetters(text)) {
            // Latin-only values (40' HC, S-448812, MSKU…) keep their own order inside a Hebrew table
            c.setRunDirection(PdfWriter.RUN_DIRECTION_LTR);
            c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        } else if (!d.rtl() && startsRtl(text)) {
            // a Hebrew value in an English form ("2 קרטונים") keeps its word order, on the left like its neighbours
            c.setRunDirection(PdfWriter.RUN_DIRECTION_RTL);
            c.setHorizontalAlignment(Element.ALIGN_RIGHT);            // mirrored by the right-to-left run
        }
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(3);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (background != null) {
            c.setBackgroundColor(background);
        }
        return c;
    }

    /** The first letter decides the direction of a text, digits and signs before it do not count. */
    static boolean startsRtl(String text) {
        return text != null && text.codePoints().filter(Character::isLetter).limit(1)
                .anyMatch(cp -> hasRtlLetters(Character.toString(cp)));
    }

    static boolean hasRtlLetters(String text) {
        return text.codePoints().anyMatch(cp -> {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(cp);
            return block == Character.UnicodeBlock.HEBREW || block == Character.UnicodeBlock.ARABIC;
        });
    }

    private static PdfPCell bordered(PdfPCell c) {
        c.setBorder(Rectangle.BOX);
        c.setBorderColor(GRID);
        c.setBorderWidth(0.5f);
        return c;
    }

    private static BaseFont loadFont(String file) {
        try (InputStream in = PdfReportExporter.class.getResourceAsStream(FONT_DIR + file)) {
            if (in == null) {
                throw new IllegalStateException("Font not on classpath: " + FONT_DIR + file);
            }
            BaseFont font = BaseFont.createFont(file, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, in.readAllBytes(), null);
            log.debug("Loaded PDF font {}", file);
            return font;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
