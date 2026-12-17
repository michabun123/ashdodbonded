package com.mnjlabs.sclad.domain;

/** DRAFT while the tally is in progress; CLOSED once "סגירת טאלי" is signed — read-only from then on. Only a report without a sheet tally can go back to DRAFT. */
public enum ReportStatus {
    DRAFT,
    CLOSED
}
