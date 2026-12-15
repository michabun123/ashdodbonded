package com.mnjlabs.sclad.dto.response;

import java.time.Instant;

public record SheetDocumentResponse(Long id, String fileName, String contentType, int sizeBytes, Instant createdAt) {
}
