package com.mnjlabs.sclad.reader;

import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.SheetDraft;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Reads the pages of one SHEET TALLY (photos or PDF) into data, and tells which item a photo of goods shows. A person
 * checks both results.
 */
public interface SheetReader {

    /** One page, already checked: JPEG, PNG, PDF, or the text of a table / document. */
    record Page(String contentType, byte[] data) {
    }

    /** An item of the sheet as printed on the papers. */
    record Candidate(int lineNo, String goods, String marks, String consignee, String forwarder, String itemRef,
                     String packageCode, int declared, BigDecimal weightKg) {
    }

    boolean enabled();

    SheetDraft read(List<Page> pages);

    /** Best match first, no matches when nothing fits. Answers within a minute or fails. */
    ItemRecognition recognize(Page photo, List<Candidate> items, Locale locale);
}
