package com.mnjlabs.sclad.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.dto.response.SheetDraft;
import com.mnjlabs.sclad.dto.response.SheetReading;
import com.mnjlabs.sclad.dto.response.SheetReading.Status;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.NotFoundException;
import com.mnjlabs.sclad.reader.SheetReader;
import com.mnjlabs.sclad.security.CurrentUser;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

/**
 * Automatic reading takes up to a minute or so, longer than the load balancer keeps a silent request open. So it runs in
 * the background and the page asks for the result. Results live in memory for 15 minutes: the service runs as one
 * instance, and a lost reading costs only one more tap. Nothing is stored until the clerk confirms the sheet.
 */
@Service
public class SheetReadingService {

    private static final Logger log = LoggerFactory.getLogger(SheetReadingService.class);
    private static final Duration KEEP = Duration.ofMinutes(15);

    private record Job(String user, Instant started, Future<SheetDraft> result) {
    }

    private final SheetReader reader;
    private final CurrentUser currentUser;
    private final MessageSource messages;
    private final ObjectMapper json;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    public SheetReadingService(SheetReader reader, CurrentUser currentUser, MessageSource messages,
                               ObjectMapper json) {
        this.reader = reader;
        this.currentUser = currentUser;
        this.messages = messages;
        this.json = json;
    }

    public SheetReading start(List<byte[]> files, List<String> hashes) {
        SheetDraft known = files.size() == hashes.size() ? known(hashes) : null;
        if (known == null && !reader.enabled()) {
            throw new BusinessValidationException("error.sheet.readOff", "Automatic reading is off");
        }
        if (files.size() > SheetTallyService.MAX_DOCUMENTS) {
            throw new BusinessValidationException("error.sheet.tooManyDocuments", "Too many documents",
                    String.valueOf(SheetTallyService.MAX_DOCUMENTS));
        }
        List<SheetReader.Page> pages = files.stream().map(b -> SheetFile.of(b).page()).toList();
        Instant now = Instant.now();
        jobs.values().removeIf(j -> j.started().plus(KEEP).isBefore(now));
        String id = UUID.randomUUID().toString();
        jobs.put(id, new Job(currentUser.username(), now, known != null
                ? CompletableFuture.completedFuture(known) : pool.submit(() -> read(id, pages))));
        log.info("Reading {} page(s) of a sheet, id={} by={}", pages.size(), id, currentUser.username());
        return new SheetReading(id, Status.READING, null, null);
    }

    /** Files whose data a person already checked (demo/known-sheets.txt), found by the hash of the original files. */
    private SheetDraft known(List<String> hashes) {
        String key = hashes.stream().map(String::toLowerCase).sorted().collect(Collectors.joining("+"));
        try {
            for (String line : new String(SheetTallyService.demoFile("known-sheets.txt"), StandardCharsets.UTF_8).lines().toList()) {
                if (line.startsWith(key + "=")) {
                    return json.readValue(SheetTallyService.demoFile(line.substring(key.length() + 1)), SheetDraft.class);
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException("The known sheets are missing from the build", e);
        }
    }

    private SheetDraft read(String id, List<SheetReader.Page> pages) {
        try {
            return reader.read(pages);
        } catch (RuntimeException e) {
            log.warn("Automatic reading {} failed: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    public SheetReading result(String id) {
        Job job = jobs.get(id);
        if (job == null || !job.user().equals(currentUser.username())) {
            throw new NotFoundException("error.sheet.readExpired", id);
        }
        return switch (job.result().state()) {
            case RUNNING -> new SheetReading(id, Status.READING, null, null);
            case SUCCESS -> new SheetReading(id, Status.DONE, job.result().resultNow(), null);
            case FAILED, CANCELLED -> new SheetReading(id, Status.FAILED, null,
                    messages.getMessage("error.sheet.readFailed", null, LocaleContextHolder.getLocale()));
        };
    }

    @PreDestroy
    void stop() {
        pool.shutdownNow();
    }
}
