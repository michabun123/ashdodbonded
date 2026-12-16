package com.mnjlabs.sclad.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** Address of the office; empty = nothing is sent to the office. */
public record OfficeEmailRequest(@Email @Size(max = 254) String email) {
}
