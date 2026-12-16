package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.TestData;
import com.mnjlabs.sclad.domain.ReportStatus;
import com.mnjlabs.sclad.domain.TallyReport;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.ReportClosedException;
import com.mnjlabs.sclad.exception.ResourceNotFoundException;
import com.mnjlabs.sclad.mapper.TallyReportMapper;
import com.mnjlabs.sclad.repository.TallyReportRepository;
import com.mnjlabs.sclad.config.TallyProperties;
import com.mnjlabs.sclad.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TallyReportServiceTest {

    @Mock
    private TallyReportRepository repository;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private PackageTypeService packageTypes;

    private TallyReportService service;
    private final TallyReportMapper mapper = new TallyReportMapper(new com.mnjlabs.sclad.mapper.SheetTallyMapper());
    private final TallyProperties props = new TallyProperties(10, 40, "Asia/Jerusalem", 30, "");
    // 2026-12-07 09:30 in Israel
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T07:30:00Z"), ZoneId.of("Asia/Jerusalem"));

    @BeforeEach
    void setUp() {
        service = new TallyReportService(repository, mapper, currentUser, props, packageTypes, clock);
        org.mockito.Mockito.lenient().when(packageTypes.isKnown(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> java.util.Set.of("CASE", "PAL", "CAGE").contains(inv.<String>getArgument(0).toUpperCase()));
        org.mockito.Mockito.lenient().when(packageTypes.activeCodes()).thenReturn("CASE, PAL, CAGE");
        org.mockito.Mockito.lenient().when(currentUser.username()).thenReturn("yossi");
        org.mockito.Mockito.lenient().when(currentUser.fullName()).thenReturn("Yossi Levi");
    }

    @Test
    void createComputesRowAndGrandTotalsAndNormalisesContainer() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TallyReportResponse res = service.create(TestData.validRequest());

        assertThat(res.containerNumber()).isEqualTo("MSKU1234567");
        assertThat(res.lines()).extracting(l -> l.total()).containsExactly(25, 7);
        assertThat(res.totalPackages()).isEqualTo(32);
        assertThat(res.totalPallets()).isEqualTo(2);
        assertThat(res.status()).isEqualTo(ReportStatus.DRAFT);
    }

    @Test
    void createFillsStartTimeDateStorekeeperAndPageAutomatically() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var req = new com.mnjlabs.sclad.dto.request.TallyReportRequest(com.mnjlabs.sclad.domain.Direction.IMPORT,
                null, null, null, null, "TGHU1", null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, List.of(TestData.line(1, 15, 15)), List.of());

        TallyReportResponse res = service.create(req);

        assertThat(res.startTime()).isEqualTo(LocalTime.of(9, 30));
        assertThat(res.unloadingDate()).isEqualTo(java.time.LocalDate.of(2026, 12, 7));
        assertThat(res.storekeeperName()).isEqualTo("Yossi Levi");
        assertThat(res.pageNumber()).isEqualTo(1);
        assertThat(res.pageCount()).isEqualTo(1);
        assertThat(res.createdBy()).isEqualTo("yossi");
    }

    @Test
    void nightShiftMayEndAfterMidnight() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var req = TestData.request(LocalTime.of(22, 0), LocalTime.of(2, 0), null, List.of());
        assertThat(service.create(req).endTime()).isEqualTo(LocalTime.of(2, 0));
    }

    @Test
    void unknownPackageTypeIsRejected() {
        var line = new com.mnjlabs.sclad.dto.request.TallyLineRequest(1, "BARREL", null, List.of(1), null);
        var req = TestData.request(null, null, null, List.of(line));
        assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(BusinessValidationException.class)
                .extracting("code").isEqualTo("error.packageType");
        verify(repository, never()).save(any());
    }

    @Test
    void columnsGrowBeyondTenUpToTheConfiguredMaximum() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Integer[] twelve = java.util.Collections.nCopies(12, 15).toArray(Integer[]::new);
        var res = service.create(TestData.request(null, null, null, List.of(TestData.line(1, twelve))));
        assertThat(res.lines().get(0).counts()).hasSize(12);
        assertThat(res.lines().get(0).total()).isEqualTo(180);
        assertThat(res.lines().get(0).loads()).isEqualTo(12);

        Integer[] tooMany = java.util.Collections.nCopies(41, 1).toArray(Integer[]::new);
        assertThatThrownBy(() -> service.create(TestData.request(null, null, null, List.of(TestData.line(1, tooMany)))))
                .extracting("code").isEqualTo("error.tooManyColumns");
    }

    @Test
    void createRejectsDuplicateLineNumbers() {
        var req = TestData.request(null, null, null, List.of(TestData.line(1, 1), TestData.line(1, 2)));
        assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(BusinessValidationException.class)
                .extracting("code").isEqualTo("error.duplicateLine");
    }

    @Test
    void getUnknownThrowsNotFound() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void closeFreezesReportAndUpdateIsThenRejected() {
        TallyReport report = new TallyReport();
        mapper.apply(TestData.validRequest(), report);
        when(repository.findById(1L)).thenReturn(Optional.of(report));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        TallyReportResponse closed = service.close(1L, null);

        assertThat(closed.status()).isEqualTo(ReportStatus.CLOSED);
        assertThat(closed.closedDate()).isNotNull();
        assertThatThrownBy(() -> service.update(1L, TestData.validRequest())).isInstanceOf(ReportClosedException.class);
        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ReportClosedException.class);
    }

    @Test
    void closeFillsEndTimeNameSignatureAndDate() {
        TallyReport report = new TallyReport();
        mapper.apply(TestData.request(LocalTime.of(8, 0), null, null, List.of(TestData.line(1, 1))), report);
        report.setSignature(null);
        when(repository.findById(1L)).thenReturn(Optional.of(report));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        TallyReportResponse res = service.close(1L, null);

        assertThat(res.endTime()).isEqualTo(LocalTime.of(9, 30));
        assertThat(res.closedByName()).isEqualTo("Yossi Levi");
        assertThat(res.signature()).isEqualTo("Yossi Levi");
        assertThat(res.closedDate()).isEqualTo(java.time.LocalDate.of(2026, 12, 7));
    }

    @Test
    void closeWithoutLinesIsRejected() {
        TallyReport report = new TallyReport();
        mapper.apply(TestData.request(null, null, null, List.of()), report);
        when(repository.findById(1L)).thenReturn(Optional.of(report));
        assertThatThrownBy(() -> service.close(1L, null)).extracting("code").isEqualTo("error.close.noLines");
    }

    @Test
    void updateMergesLinesByNumber() {
        TallyReport report = new TallyReport();
        mapper.apply(TestData.validRequest(), report);
        var firstLine = report.getLines().get(0);
        when(repository.findById(1L)).thenReturn(Optional.of(report));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var req = TestData.request(null, null, null, List.of(TestData.line(1, 3), TestData.line(5, 4)));
        TallyReportResponse res = service.update(1L, req);

        assertThat(res.lines()).extracting(l -> l.lineNo()).containsExactly(1, 5);
        assertThat(report.getLines().get(0)).isSameAs(firstLine); // updated in place, not re-inserted
        assertThat(res.totalPackages()).isEqualTo(7);
    }
}
