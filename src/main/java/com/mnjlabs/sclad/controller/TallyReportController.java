package com.mnjlabs.sclad.controller;

import com.mnjlabs.sclad.dto.request.CloseRequest;
import com.mnjlabs.sclad.dto.request.TallyReportRequest;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.dto.response.TallyReportSummary;
import com.mnjlabs.sclad.export.ExportFormat;
import com.mnjlabs.sclad.export.ExportedFile;
import com.mnjlabs.sclad.export.ReportExportService;
import com.mnjlabs.sclad.mail.ReportEmailRequest;
import com.mnjlabs.sclad.mail.ReportMailService;
import com.mnjlabs.sclad.service.OfficeService;
import com.mnjlabs.sclad.service.TallyReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/tally-reports")
@Tag(name = "Tally reports", description = "Digital TALLY REPORT (import/export)")
public class TallyReportController {

    private final TallyReportService service;
    private final ReportExportService exports;
    private final ReportMailService mail;
    private final OfficeService office;

    public TallyReportController(TallyReportService service, ReportExportService exports, ReportMailService mail,
                                 OfficeService office) {
        this.service = service;
        this.exports = exports;
        this.mail = mail;
        this.office = office;
    }

    @GetMapping
    @Operation(summary = "List / search reports (container, vessel, customer, manifest)")
    public Page<TallyReportSummary> list(@RequestParam(required = false) String q,
                                         @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC)
                                         Pageable pageable) {
        return service.search(q, pageable);
    }

    @GetMapping("/{id}")
    public TallyReportResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<TallyReportResponse> create(@Valid @RequestBody TallyReportRequest request) {
        TallyReportResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public TallyReportResponse update(@PathVariable Long id, @Valid @RequestBody TallyReportRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Close the tally (סגירת טאלי) — the report becomes read-only")
    public TallyReportResponse close(@PathVariable Long id, @Valid @RequestBody(required = false) CloseRequest request) {
        return service.close(id, request == null ? null : request.note());
    }

    @PostMapping("/{id}/reopen")
    @Operation(summary = "Open a completed report again; only a report without a sheet tally")
    public TallyReportResponse reopen(@PathVariable Long id) {
        return service.reopen(id);
    }

    @PostMapping("/{id}/send-to-office")
    @Operation(summary = "E-mail the report as PDF, with its closing note, to the office address of the settings")
    public ResponseEntity<Void> sendToOffice(@PathVariable Long id, Locale locale) {
        office.send(id, locale);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/{id}/export")
    @Operation(summary = "Download the report as PDF or Word (format=pdf|docx), labels in the Accept-Language language")
    public ResponseEntity<byte[]> export(@PathVariable Long id, @RequestParam(defaultValue = "pdf") String format,
                                         Locale locale) {
        ExportedFile file = exports.export(id, ExportFormat.from(format), locale);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename()).build().toString())   // ASCII-only name: plain filename, readable by every browser
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }

    @PostMapping("/{id}/email")
    @Operation(summary = "E-mail the report as an attachment (needs SPRING_MAIL_HOST and MAIL_FROM)")
    public ResponseEntity<Void> email(@PathVariable Long id, @Valid @RequestBody ReportEmailRequest request, Locale locale) {
        mail.send(id, request, locale);
        return ResponseEntity.accepted().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
