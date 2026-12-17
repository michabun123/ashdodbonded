package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.ReportStatus;
import com.mnjlabs.sclad.domain.SheetItem;
import com.mnjlabs.sclad.domain.TallyReport;
import com.mnjlabs.sclad.dto.request.TallyReportRequest;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.dto.response.TallyReportSummary;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.ReportClosedException;
import com.mnjlabs.sclad.exception.ResourceNotFoundException;
import com.mnjlabs.sclad.mapper.TallyReportMapper;
import com.mnjlabs.sclad.repository.TallyReportRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mnjlabs.sclad.config.TallyProperties;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class TallyReportService {

    private static final Logger log = LoggerFactory.getLogger(TallyReportService.class);

    private final TallyReportRepository repository;
    private final TallyReportMapper mapper;
    private final CurrentUser currentUser;
    private final TallyProperties props;
    private final PackageTypeService packageTypes;
    private final Clock clock;

    public TallyReportService(TallyReportRepository repository, TallyReportMapper mapper, CurrentUser currentUser,
                              TallyProperties props, PackageTypeService packageTypes, Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.props = props;
        this.packageTypes = packageTypes;
        this.clock = clock;
    }

    public Page<TallyReportSummary> search(String query, Pageable pageable) {
        String q = query == null ? "" : query.strip().toLowerCase(java.util.Locale.ROOT);
        return repository.search(q, pageable).map(mapper::toSummary);
    }

    public TallyReportResponse get(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public TallyReportResponse create(TallyReportRequest request) {
        validate(request);
        TallyReport report = new TallyReport();
        mapper.apply(request, report);
        settleApprovals(report);
        autoFillOnCreate(report);
        report.setCreatedBy(currentUser.username());
        report.setUpdatedBy(currentUser.username());
        TallyReport saved = repository.save(report);
        log.info("Created tally report id={} container={} by={}", saved.getId(), saved.getContainerNumber(), saved.getCreatedBy());
        return mapper.toResponse(saved);
    }

    @Transactional
    public TallyReportResponse update(Long id, TallyReportRequest request) {
        TallyReport report = findEditable(id);
        validate(request);
        mapper.apply(request, report);
        settleApprovals(report);
        report.setUpdatedBy(currentUser.username());
        log.info("Updated tally report id={} by={}", id, report.getUpdatedBy());
        return mapper.toResponse(repository.saveAndFlush(report));
    }

    /**
     * "סגירת טאלי" — freezes the report. Anything left empty is filled automatically:
     * end time = now, closing name / signature = the signed-in user, closing date = today.
     */
    @Transactional
    public TallyReportResponse close(Long id, String note) {
        TallyReport report = findEditable(id);
        if (report.getLines().isEmpty()) {
            throw new BusinessValidationException("error.close.noLines", "A tally without package lines cannot be closed");
        }
        report.setClosingNote(note == null || note.isBlank() ? null : note.strip());
        String me = currentUser.fullName();
        if (report.getStartTime() == null) {
            report.setStartTime(nowTime());
        }
        if (report.getEndTime() == null) {
            report.setEndTime(nowTime());
        }
        if (report.getClosedByName() == null) {
            report.setClosedByName(me);
        }
        if (report.getSignature() == null) {
            report.setSignature(me);
        }
        if (report.getClosedDate() == null) {
            report.setClosedDate(LocalDate.now(clock));
        }
        report.setStatus(ReportStatus.CLOSED);
        report.setUpdatedBy(currentUser.username());
        log.info("Closed tally report id={} by={}", id, report.getClosedByName());
        return mapper.toResponse(repository.saveAndFlush(report));
    }

    /**
     * Takes "complete" back: the report can be edited again, nothing in it changes. Only for a report without a sheet tally;
     * a closed sheet tally was sent to the office and stays final.
     */
    @Transactional
    public TallyReportResponse reopen(Long id) {
        TallyReport report = find(id);
        if (report.getSheet() != null) {
            throw new BusinessValidationException("error.reopen.sheet", "A closed sheet tally cannot be opened again");
        }
        if (!report.isClosed()) {
            return mapper.toResponse(report);
        }
        report.setStatus(ReportStatus.DRAFT);
        report.setUpdatedBy(currentUser.username());
        log.info("Reopened tally report id={} by={}", id, report.getUpdatedBy());
        return mapper.toResponse(repository.saveAndFlush(report));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findEditable(id));
        log.info("Deleted tally report id={} by={}", id, currentUser.username());
    }

    /**
     * Whatever the client sends: an approval counts only for a complete item, "partially done" only for a smaller count with a
     * note, and both only when labels were printed for exactly this count and no problem is open. A later change of the count
     * removes them.
     */
    private void settleApprovals(TallyReport report) {
        Map<Integer, Integer> declared = report.getSheet() == null ? Map.of()
                : report.getSheet().getItems().stream().collect(Collectors.toMap(SheetItem::getLineNo, SheetItem::getDeclared));
        report.getLines().forEach(l -> {
            Integer expected = declared.get(l.getLineNo());
            boolean ready = expected != null && l.hasLabels() && !l.isIssue();
            l.setApproved(l.isApproved() && ready && l.total() == expected);
            l.setPartialDone(l.isPartialDone() && ready && l.total() > 0 && l.total() < expected && l.getNote() != null);
            l.approveBy(currentUser.username(), clock.instant());
        });
    }

    private TallyReport find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
    }

    private TallyReport findEditable(Long id) {
        TallyReport report = find(id);
        if (report.isClosed()) {
            throw new ReportClosedException(id);
        }
        return report;
    }

    /** New report: start time = now, page 1/1, unloading date = today, storekeeper = signed-in user. */
    private void autoFillOnCreate(TallyReport r) {
        if (r.getStartTime() == null) {
            r.setStartTime(nowTime());
        }
        if (r.getUnloadingDate() == null) {
            r.setUnloadingDate(LocalDate.now(clock));
        }
        if (r.getPageNumber() == null) {
            r.setPageNumber(1);
        }
        if (r.getPageCount() == null) {
            r.setPageCount(Math.max(1, r.getPageNumber()));
        }
        if (r.getStorekeeperName() == null) {
            r.setStorekeeperName(currentUser.fullName());
        }
    }

    private LocalTime nowTime() {
        return LocalTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    }

    // End time before start time is allowed: a night shift that runs past midnight.
    private void validate(TallyReportRequest r) {
        if (r.pageNumber() != null && r.pageCount() != null && r.pageNumber() > r.pageCount()) {
            throw new BusinessValidationException("error.pageNumber", "Page number cannot exceed page count");
        }
        if (r.lines() != null) {
            Set<Integer> seen = new HashSet<>();
            r.lines().forEach(l -> {
                if (!seen.add(l.lineNo())) {
                    throw new BusinessValidationException("error.duplicateLine", "Duplicate line number " + l.lineNo(), String.valueOf(l.lineNo()));
                }
                if (l.packageType() != null && !l.packageType().isBlank() && !packageTypes.isKnown(l.packageType())) {
                    throw new BusinessValidationException("error.packageType", "Unknown package type " + l.packageType(),
                            l.packageType(), packageTypes.activeCodes());
                }
                if (l.counts() != null && l.counts().size() > props.maxColumns()) {
                    throw new BusinessValidationException("error.tooManyColumns", "Too many count columns",
                            String.valueOf(props.maxColumns()));
                }
            });
        }
    }
}
