package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.Size;

/** Optional body of "close the tally". */
public record CloseRequest(@Size(max = 1000) String note) {
}
