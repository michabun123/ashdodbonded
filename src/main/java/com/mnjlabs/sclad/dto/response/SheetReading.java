package com.mnjlabs.sclad.dto.response;

/** State of an automatic reading. {@code sheet} is present when DONE, {@code error} (translated) when FAILED. */
public record SheetReading(String id, Status status, SheetDraft sheet, String error) {

    public enum Status { READING, DONE, FAILED }
}
