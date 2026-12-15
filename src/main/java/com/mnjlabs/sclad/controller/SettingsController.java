package com.mnjlabs.sclad.controller;

import com.mnjlabs.sclad.config.TallyProperties;
import com.mnjlabs.sclad.dto.response.PackageTypeResponse;
import com.mnjlabs.sclad.reader.SheetReader;
import com.mnjlabs.sclad.service.PackageTypeService;
import com.mnjlabs.sclad.mail.ReportMailService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Settings the UI needs to build the tally table (active package types, columns, photo limit). */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    public record Settings(List<PackageTypeResponse> packageTypes, int minColumns, int maxColumns,
                           int maxPhotos, LocalDate today, boolean mailEnabled, boolean sheetReading) {
    }

    private final TallyProperties props;
    private final Clock clock;
    private final ReportMailService mail;
    private final PackageTypeService packageTypes;
    private final SheetReader reader;

    public SettingsController(TallyProperties props, Clock clock, ReportMailService mail, PackageTypeService packageTypes,
                              SheetReader reader) {
        this.props = props;
        this.clock = clock;
        this.mail = mail;
        this.packageTypes = packageTypes;
        this.reader = reader;
    }

    @GetMapping
    public Settings get() {
        return new Settings(packageTypes.active(), props.minColumns(), props.maxColumns(),
                props.maxPhotos(), LocalDate.now(clock), mail.enabled(), reader.enabled());
    }
}
