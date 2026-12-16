package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.AppSetting;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.mail.ReportEmailRequest;
import com.mnjlabs.sclad.mail.ReportMailService;
import com.mnjlabs.sclad.repository.AppSettingRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OfficeServiceTest {

    private final AppSettingRepository settings = mock(AppSettingRepository.class);
    private final TallyReportService reports = mock(TallyReportService.class);
    private final ReportMailService mail = mock(ReportMailService.class);
    private final OfficeService office = new OfficeService(settings, reports, mail, mock(CurrentUser.class));

    @Test
    void sendsThePdfWithTheClosingNoteToTheConfiguredAddress() {
        when(settings.findById("OFFICE_EMAIL")).thenReturn(Optional.of(new AppSetting("OFFICE_EMAIL", "office@example.com")));
        TallyReportResponse report = mock(TallyReportResponse.class);
        when(report.closingNote()).thenReturn("One box is wet");
        when(reports.get(7L)).thenReturn(report);

        office.send(7L, Locale.ENGLISH);

        verify(mail).send(7L, new ReportEmailRequest(List.of("office@example.com"), "One box is wet", "pdf"), Locale.ENGLISH);
    }

    @Test
    void withoutAnAddressNothingIsSent() {
        when(settings.findById("OFFICE_EMAIL")).thenReturn(Optional.of(new AppSetting("OFFICE_EMAIL", "")));
        assertThatThrownBy(() -> office.send(7L, Locale.ENGLISH)).extracting("code").isEqualTo("error.office.noEmail");
        verifyNoInteractions(mail);
    }
}
