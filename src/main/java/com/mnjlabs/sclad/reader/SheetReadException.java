package com.mnjlabs.sclad.reader;

/** The paper could not be read automatically; the clerk can still type the data. */
public class SheetReadException extends RuntimeException {

    public SheetReadException(String message, Throwable cause) {
        super(message, cause);
    }
}
