package com.mnjlabs.sclad.export;

import java.util.List;

/**
 * Format-neutral, already-translated view of a tally report. Built once by {@link ReportDocumentBuilder}
 * and rendered by each {@link ReportExporter}, so PDF and Word always show the same content.
 *
 * @param rtl          true for Hebrew: tables run right-to-left
 * @param company      company line of the paper form, may be empty
 * @param export       direction of the report: false = IMPORT, true = EXPORT
 * @param header       the 13 fields of the header box, in the order of the paper form
 * @param table        the package table; a line with more than ten loads takes several rows ("lanes")
 * @param closing      nine fields, three per row like the paper form
 * @param photos       damage photos with a ready caption ("Line 2 · torn carton"); empty = no photo page
 */
public record ReportDocument(
        boolean rtl,
        String title,
        String company,
        boolean export,
        String status,
        String page,
        List<Field> header,
        String packagesTitle,
        PackageTable table,
        String remarksTitle,
        List<String> remarkHeaders,
        List<List<String>> remarkRows,
        String closingTitle,
        List<Field> closing,
        String footer,
        String photosTitle,
        List<Photo> photos
) {
    public record Field(String label, String value) {
    }

    /**
     * @param headers   line no, package type, marks, ten count columns, total, pallets
     * @param rows      same width as {@code headers}; a row without a line number is the next lane of the line above:
     *                  its first three cells are merged upwards and the line total stands in the last lane
     * @param totalsRow same width as {@code headers}: label first, totals in the last two cells
     */
    public record PackageTable(List<String> headers, List<List<String>> rows, List<String> totalsRow) {

        static final int SMALL_MARKS_FROM = 36;

        /** How many rows the line starting at {@code row} takes; 0 for a follow-up lane. */
        public int lanes(int row) {
            if (rows.get(row).get(0).isEmpty()) {
                return 0;
            }
            int end = row + 1;
            while (end < rows.size() && rows.get(end).get(0).isEmpty()) {
                end++;
            }
            return end - row;
        }

        /** Marks copied from a sheet tally are long: printed small, so a line stays about three text rows high. */
        public boolean smallMarks(int row) {
            return rows.get(row).get(2).length() > SMALL_MARKS_FROM;
        }

        /** Row height in points: the paper's height, less when many lanes have to fit on the same page. */
        public float rowHeight(float normal, float available) {
            return Math.max(12.5f, Math.min(normal, available / rows.size()));
        }
    }

    /** An embedded image; {@code width}/{@code height} in pixels keep the aspect ratio when scaled to fit. */
    public record Photo(String caption, String contentType, byte[] data, int width, int height) {
        public boolean png() {
            return "image/png".equals(contentType);
        }
    }
}
