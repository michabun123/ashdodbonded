package com.mnjlabs.sclad.controller;

import com.mnjlabs.sclad.dto.request.SheetTallyRequest;
import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.SheetDocumentResponse;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.dto.response.SheetReading;
import com.mnjlabs.sclad.service.ItemRecognitionService;
import com.mnjlabs.sclad.service.SheetReadingService;
import com.mnjlabs.sclad.service.SheetTallyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** SHEET TALLY: the declared content of a container. Counting goes through the tally report (its lines). */
@RestController
@RequestMapping("/api/v1/sheets")
@Tag(name = "Sheet tally")
public class SheetTallyController {

    private final SheetTallyService service;
    private final SheetReadingService reading;
    private final ItemRecognitionService recognition;

    public SheetTallyController(SheetTallyService service, SheetReadingService reading, ItemRecognitionService recognition) {
        this.service = service;
        this.reading = reading;
        this.recognition = recognition;
    }

    @PostMapping
    @Operation(summary = "Load a sheet: creates it with a pre-filled tally report; returns the report, the sheet inside")
    public ResponseEntity<TallyReportResponse> load(@Valid @RequestBody SheetTallyRequest request) {
        return created(service.load(request));
    }

    @PostMapping("/demo")
    @Operation(summary = "Load a fresh copy of the sample container (7 items, 2 scanned pages)")
    public ResponseEntity<TallyReportResponse> demo() {
        return created(service.loadDemo());
    }

    @PostMapping(path = "/readings", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Read photos / PDF of a sheet automatically; ask for the result at /readings/{id}. Nothing is saved")
    public SheetReading read(@RequestPart("file") List<MultipartFile> files,
                             @RequestParam(name = "sha256", required = false) List<String> hashes) throws IOException {
        List<byte[]> pages = new ArrayList<>();
        for (MultipartFile f : files) {
            pages.add(f.getBytes());
        }
        return reading.start(pages, hashes == null ? List.of() : hashes);
    }

    @GetMapping("/samples/{number}")
    @Operation(summary = "A page of the sample sheet (1 or 2), the photo itself")
    public ResponseEntity<byte[]> sample(@PathVariable int number) {
        return file(SheetTallyService.samplePage(number));
    }

    @GetMapping("/readings/{id}")
    public SheetReading reading(@PathVariable String id) {
        return reading.result(id);
    }

    @PostMapping(path = "/{sheetId}/recognitions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Which item is on this photo (goods or label)? Up to 3 suggestions, best first. Nothing is saved")
    public ItemRecognition recognize(@PathVariable Long sheetId, @RequestPart("file") MultipartFile photo) throws IOException {
        return recognition.recognize(sheetId, photo.getBytes(), LocaleContextHolder.getLocale());
    }

    @GetMapping("/{sheetId}/documents")
    public List<SheetDocumentResponse> documents(@PathVariable Long sheetId) {
        return service.documents(sheetId);
    }

    @PostMapping(path = "/{sheetId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Attach an original paper (photo, PDF, Excel, Word, CSV; max 8 MB)")
    public SheetDocumentResponse addDocument(@PathVariable Long sheetId, @RequestPart("file") MultipartFile file)
            throws IOException {
        return service.addDocument(sheetId, file.getOriginalFilename(), file.getBytes());
    }

    @GetMapping("/{sheetId}/documents/{documentId}")
    public ResponseEntity<byte[]> document(@PathVariable Long sheetId, @PathVariable Long documentId) {
        return file(service.document(sheetId, documentId));
    }

    /** Photos and PDF open in the browser; Excel, Word and text files are downloaded. */
    private static ResponseEntity<byte[]> file(SheetTallyService.DocumentFile d) {
        boolean viewable = d.contentType().startsWith("image/") || d.contentType().equals(MediaType.APPLICATION_PDF_VALUE);
        ContentDisposition.Builder disposition = viewable ? ContentDisposition.inline() : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.filename(d.fileName(), StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())   // a document never changes
                .body(d.data());
    }

    private static ResponseEntity<TallyReportResponse> created(TallyReportResponse report) {
        return ResponseEntity.created(URI.create("/api/v1/tally-reports/" + report.id())).body(report);
    }
}
