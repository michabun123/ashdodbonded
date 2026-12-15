package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.reader.SheetReader;
import org.apache.poi.extractor.ExtractorFactory;
import org.apache.poi.extractor.POITextExtractor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A file a SHEET TALLY can arrive in: photo (JPEG, PNG), PDF, Excel, Word, CSV or text. Recognised by content, never by
 * the name. Other photo formats (HEIC, WebP) are turned into JPEG by the browser before they are sent.
 */
record SheetFile(String contentType, byte[] data) {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String XLS = "application/vnd.ms-excel";
    private static final String TEXT = "text/plain";
    private static final int MAX_TEXT = 200_000;

    static SheetFile of(byte[] b) {
        if (starts(b, "%PDF-")) {
            return new SheetFile("application/pdf", b);
        }
        if (PhotoService.sniff(b) != null) {
            PhotoService.Decoded image = PhotoService.decode(b);
            return new SheetFile(image.contentType(), image.data());
        }
        String type = starts(b, "PK") ? officeType(b)
                : b.length > 8 && (b[0] & 0xff) == 0xD0 && (b[1] & 0xff) == 0xCF ? XLS
                : b.length > 0 && text(b) != null ? TEXT : null;
        if (type == null) {
            throw unsupported();
        }
        return new SheetFile(type, b);
    }

    /** Photos and PDF are looked at; tables and texts are sent as text. */
    SheetReader.Page page() {
        if (contentType.startsWith("image/") || contentType.equals("application/pdf")) {
            return new SheetReader.Page(contentType, data);
        }
        String text = text(data);
        if (!contentType.equals(TEXT)) {
            try (POITextExtractor extractor = ExtractorFactory.createExtractor(new ByteArrayInputStream(data))) {
                text = extractor.getText();
            } catch (IOException | RuntimeException e) {
                throw unsupported();
            }
        }
        if (text.length() > MAX_TEXT) {
            throw new BusinessValidationException("error.sheet.tooLong", "Too much text for one sheet");
        }
        return new SheetReader.Page(TEXT, text.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean starts(byte[] b, String magic) {
        return b.length > magic.length()
                && new String(b, 0, magic.length(), StandardCharsets.ISO_8859_1).equals(magic);
    }

    private static String officeType(byte[] b) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(b))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.getName().startsWith("xl/")) {
                    return XLSX;
                }
                if (e.getName().startsWith("word/")) {
                    return DOCX;
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
        return null;
    }

    /** UTF-8, or the Hebrew Windows code page old systems export; null when it is not text. */
    private static String text(byte[] b) {
        for (byte c : b) {
            if (c >= 0 && c < 9) {
                return null;
            }
        }
        for (Charset set : new Charset[]{StandardCharsets.UTF_8, Charset.forName("windows-1255")}) {
            try {
                return set.newDecoder().decode(ByteBuffer.wrap(b)).toString();
            } catch (CharacterCodingException e) {
                // try the next one
            }
        }
        return null;
    }

    private static BusinessValidationException unsupported() {
        return new BusinessValidationException("error.sheet.documentType", "Unsupported file");
    }
}
