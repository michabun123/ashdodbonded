package com.mnjlabs.sclad.exception;

/** The photo could not be compared with the items; the person chooses the item by hand. */
public class RecognitionFailedException extends LocalizedException {

    public RecognitionFailedException(Throwable cause) {
        super("error.recognize.failed", "Recognising the item failed");
        initCause(cause);
    }
}
