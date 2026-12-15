package com.mnjlabs.sclad.reader;

import com.mnjlabs.sclad.dto.response.SheetDraft;

import java.util.List;

/** Reads the pages of one SHEET TALLY (photos or PDF) into data. The clerk checks the result before it is loaded. */
public interface SheetReader {

    /** One page, already checked: JPEG, PNG, PDF, or the text of a table / document. */
    record Page(String contentType, byte[] data) {
    }

    boolean enabled();

    SheetDraft read(List<Page> pages);
}
