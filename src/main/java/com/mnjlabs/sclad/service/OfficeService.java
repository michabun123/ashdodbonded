package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.AppSetting;
import com.mnjlabs.sclad.dto.response.TallyReportResponse;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.mail.ReportEmailRequest;
import com.mnjlabs.sclad.mail.ReportMailService;
import com.mnjlabs.sclad.repository.AppSettingRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/** The office that gets every finished tally: its address (changed by the admin) and the sending. */
@Service
public class OfficeService {

    private static final Logger log = LoggerFactory.getLogger(OfficeService.class);
    static final String OFFICE_EMAIL = "OFFICE_EMAIL";

    private final AppSettingRepository settings;
    private final TallyReportService reports;
    private final ReportMailService mail;
    private final CurrentUser currentUser;

    public OfficeService(AppSettingRepository settings, TallyReportService reports, ReportMailService mail, CurrentUser currentUser) {
        this.settings = settings;
        this.reports = reports;
        this.mail = mail;
        this.currentUser = currentUser;
    }

    /** Empty when no address is set. */
    public String email() {
        return settings.findById(OFFICE_EMAIL).map(AppSetting::getValue).orElse("");
    }

    public void changeEmail(String email) {
        settings.save(new AppSetting(OFFICE_EMAIL, email == null ? "" : MailContactService.normaliseEmail(email)));
        log.info("Office e-mail address changed by {}", currentUser.username());          // no address in the log
    }

    /** Sends the report as PDF with its closing note. Apart from closing, so a failed e-mail can be sent again. */
    public void send(Long reportId, Locale locale) {
        String to = email();
        if (to.isBlank()) {
            throw new BusinessValidationException("error.office.noEmail", "The e-mail address of the office is not set");
        }
        TallyReportResponse report = reports.get(reportId);
        mail.send(reportId, new ReportEmailRequest(List.of(to), report.closingNote(), "pdf"), locale);
    }
}
