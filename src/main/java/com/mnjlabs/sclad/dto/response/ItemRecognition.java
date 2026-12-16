package com.mnjlabs.sclad.dto.response;

import java.util.List;

/**
 * A guess which item of the sheet is on a photo, best match first; no matches when nothing fits.
 *
 * @param seen what was read on the label or recognised, for the person to compare
 */
public record ItemRecognition(String seen, List<Match> matches) {

    /** @param reason one short sentence in the language of the user */
    public record Match(int lineNo, Confidence confidence, String reason) {
    }

    public enum Confidence { HIGH, MEDIUM, LOW }
}
