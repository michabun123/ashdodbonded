package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.ItemRecognition.Match;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.RecognitionFailedException;
import com.mnjlabs.sclad.reader.SheetReadException;
import com.mnjlabs.sclad.reader.SheetReader;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * "Which item is this?": a photo of the goods or their label is compared with the items of one sheet. It is only a
 * suggestion: nothing is counted and the photo is not stored. Not transactional on purpose, so that no database
 * connection is held while the reading service thinks.
 */
@Service
public class ItemRecognitionService {

    private static final Logger log = LoggerFactory.getLogger(ItemRecognitionService.class);
    private static final int MAX_MATCHES = 3;

    private final SheetReader reader;
    private final SheetTallyService sheets;
    private final CurrentUser currentUser;

    public ItemRecognitionService(SheetReader reader, SheetTallyService sheets, CurrentUser currentUser) {
        this.reader = reader;
        this.sheets = sheets;
        this.currentUser = currentUser;
    }

    public ItemRecognition recognize(Long sheetId, byte[] photo, Locale locale) {
        if (!reader.enabled()) {
            throw new BusinessValidationException("error.recognize.off", "Recognising is off");
        }
        List<SheetReader.Candidate> items = sheets.candidates(sheetId);
        PhotoService.Decoded image = PhotoService.decode(photo);
        ItemRecognition guess;
        try {
            guess = reader.recognize(new SheetReader.Page(image.contentType(), image.data()), items, locale);
        } catch (SheetReadException e) {
            log.warn("Recognising an item of sheet {} failed: {}", sheetId, e.getMessage(), e);
            throw new RecognitionFailedException(e);
        }
        // only lines that exist, each once: the answer is never trusted blindly
        Set<Integer> open = items.stream().map(SheetReader.Candidate::lineNo).collect(Collectors.toCollection(HashSet::new));
        List<Match> matches = guess.matches().stream().filter(m -> open.remove(m.lineNo())).limit(MAX_MATCHES).toList();
        log.info("Recognised an item of sheet {}: {} by={}", sheetId,
                matches.stream().map(m -> m.lineNo() + " " + m.confidence()).toList(), currentUser.username());
        return new ItemRecognition(guess.seen(), matches);
    }
}
