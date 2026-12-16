package com.mnjlabs.sclad.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.domain.SheetDocument;
import com.mnjlabs.sclad.domain.SheetTally;
import com.mnjlabs.sclad.domain.TallyReport;
import com.mnjlabs.sclad.dto.request.SheetTallyRequest;
import com.mnjlabs.sclad.dto.response.SheetDocumentResponse;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.NotFoundException;
import com.mnjlabs.sclad.exception.ResourceNotFoundException;
import com.mnjlabs.sclad.mapper.SheetTallyMapper;
import com.mnjlabs.sclad.mapper.TallyReportMapper;
import com.mnjlabs.sclad.reader.SheetReader;
import com.mnjlabs.sclad.repository.SheetDocumentRepository;
import com.mnjlabs.sclad.repository.SheetTallyRepository;
import com.mnjlabs.sclad.repository.TallyReportRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Loads a SHEET TALLY. Loading creates both documents of the container in one transaction: the sheet, and the tally
 * report already filled with everything the sheet knows. From then on counting happens only in the report lines.
 */
@Service
@Transactional(readOnly = true)
public class SheetTallyService {

    private static final Logger log = LoggerFactory.getLogger(SheetTallyService.class);
    static final int MAX_DOCUMENTS = 10;
    private static final List<String> DEMO_PAGES = List.of("sheet-tally-page-1.jpg", "sheet-tally-page-2.jpg");

    /** An original paper, ready to send. */
    public record DocumentFile(String fileName, String contentType, byte[] data) {
    }

    private final SheetTallyRepository sheets;
    private final SheetDocumentRepository documents;
    private final TallyReportRepository reports;
    private final TallyReportService reportService;
    private final SheetTallyMapper mapper;
    private final TallyReportMapper reportMapper;
    private final CurrentUser currentUser;
    private final ObjectMapper json;

    public SheetTallyService(SheetTallyRepository sheets, SheetDocumentRepository documents,
                             TallyReportRepository reports, TallyReportService reportService, SheetTallyMapper mapper,
                             TallyReportMapper reportMapper, CurrentUser currentUser, ObjectMapper json) {
        this.sheets = sheets;
        this.documents = documents;
        this.reports = reports;
        this.reportService = reportService;
        this.mapper = mapper;
        this.reportMapper = reportMapper;
        this.currentUser = currentUser;
        this.json = json;
    }

    @Transactional
    public TallyReportResponse load(SheetTallyRequest request) {
        SheetTally sheet = sheets.save(mapper.toEntity(request));
        Long reportId = reportService.create(mapper.toReport(sheet)).id();
        TallyReport report = reports.findById(reportId).orElseThrow(() -> new ResourceNotFoundException(reportId));
        report.setSheet(sheet);
        report.setStartTime(null);      // loading the papers is not the start of the work; the first count is
        log.info("Loaded sheet tally id={} container={} items={} report={} by={}", sheet.getId(),
                sheet.getContainerNumber(), sheet.getItems().size(), reportId, currentUser.username());
        return reportMapper.toResponse(reports.saveAndFlush(report));
    }

    /** A fresh copy of the sample container, with its scanned pages, for demonstrations. */
    @Transactional
    public TallyReportResponse loadDemo() {
        try {
            TallyReportResponse report = load(json.readValue(demoFile("sheet-tally.json"), SheetTallyRequest.class));
            for (String page : DEMO_PAGES) {
                addDocument(report.sheet().id(), page, demoFile(page));
            }
            return report;
        } catch (IOException e) {
            throw new UncheckedIOException("The demo sheet is missing from the build", e);
        }
    }

    /** The sample pages themselves, so they are at hand on every device. */
    public static DocumentFile samplePage(int number) {
        if (number < 1 || number > DEMO_PAGES.size()) {
            throw new NotFoundException("error.sheet.documentNotFound", number);
        }
        try {
            String name = DEMO_PAGES.get(number - 1);
            return new DocumentFile(name, MediaType.IMAGE_JPEG_VALUE, demoFile(name));
        } catch (IOException e) {
            throw new UncheckedIOException("The demo sheet is missing from the build", e);
        }
    }

    /** What the papers say about every item, to compare a photo with. */
    public List<SheetReader.Candidate> candidates(Long sheetId) {
        return find(sheetId).getItems().stream().map(i -> new SheetReader.Candidate(i.getLineNo(), i.getGoods(), i.getMarks(),
                i.getConsignee(), i.getForwarder(), i.getItemRef(), i.getPackageCode(), i.getDeclared(), i.getWeightKg())).toList();
    }

    public List<SheetDocumentResponse> documents(Long sheetId) {
        return documents.listBySheet(find(sheetId).getId());
    }

    public DocumentFile document(Long sheetId, Long documentId) {
        SheetDocument d = documents.findByIdAndSheetId(documentId, sheetId)
                .orElseThrow(() -> new NotFoundException("error.sheet.documentNotFound", documentId));
        return new DocumentFile(d.getFileName(), d.getContentType(), d.getData());
    }

    @Transactional
    public SheetDocumentResponse addDocument(Long sheetId, String fileName, byte[] content) {
        SheetTally sheet = find(sheetId);
        if (documents.countBySheetId(sheetId) >= MAX_DOCUMENTS) {
            throw new BusinessValidationException("error.sheet.tooManyDocuments", "Too many documents",
                    String.valueOf(MAX_DOCUMENTS));
        }
        SheetFile file = SheetFile.of(content);
        SheetDocument d = documents.save(new SheetDocument(sheet, cleanName(fileName), file.contentType(), file.data(),
                currentUser.username()));
        log.info("Document {} ({}, {} bytes) added to sheet {} by {}", d.getId(), file.contentType(), d.getSizeBytes(), sheetId,
                currentUser.username());
        return new SheetDocumentResponse(d.getId(), d.getFileName(), d.getContentType(), d.getSizeBytes(), d.getCreatedAt());
    }

    private SheetTally find(Long id) {
        return sheets.findById(id).orElseThrow(() -> new NotFoundException("error.sheet.notFound", id));
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.replaceAll("[\\\\/\\p{Cntrl}\"]", "_").strip();
        return n.isEmpty() ? "document" : n.substring(0, Math.min(150, n.length()));
    }

    static byte[] demoFile(String name) throws IOException {
        try (InputStream in = new ClassPathResource("demo/" + name).getInputStream()) {
            return in.readAllBytes();
        }
    }
}
