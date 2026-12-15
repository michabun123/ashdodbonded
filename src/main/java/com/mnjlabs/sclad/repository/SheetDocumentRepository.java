package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.SheetDocument;
import com.mnjlabs.sclad.dto.response.SheetDocumentResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SheetDocumentRepository extends JpaRepository<SheetDocument, Long> {

    /** Metadata only - the file bytes are not read. */
    @Query("""
            select new com.mnjlabs.sclad.dto.response.SheetDocumentResponse(d.id, d.fileName, d.contentType, d.sizeBytes, d.createdAt)
            from SheetDocument d where d.sheet.id = :sheetId order by d.id""")
    List<SheetDocumentResponse> listBySheet(@Param("sheetId") Long sheetId);

    Optional<SheetDocument> findByIdAndSheetId(Long id, Long sheetId);

    long countBySheetId(Long sheetId);
}
