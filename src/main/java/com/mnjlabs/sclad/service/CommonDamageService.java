package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.CommonDamage;
import com.mnjlabs.sclad.dto.request.CommonDamageRequest;
import com.mnjlabs.sclad.dto.request.ReportDamageRequest;
import com.mnjlabs.sclad.dto.response.CommonDamageResponse;
import com.mnjlabs.sclad.exception.BusinessValidationException;
import com.mnjlabs.sclad.exception.ConflictException;
import com.mnjlabs.sclad.exception.NotFoundException;
import com.mnjlabs.sclad.repository.CommonDamageRepository;
import com.mnjlabs.sclad.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** The common damage remarks offered in a report. Reports hold plain text, so no change here ever changes a report. */
@Service
@Transactional(readOnly = true)
public class CommonDamageService {

    private static final Logger log = LoggerFactory.getLogger(CommonDamageService.class);

    private final CommonDamageRepository damages;
    private final CurrentUser currentUser;

    public CommonDamageService(CommonDamageRepository damages, CurrentUser currentUser) {
        this.damages = damages;
        this.currentUser = currentUser;
    }

    public List<CommonDamageResponse> list() {
        return damages.findAllByOrderBySortOrderAscTextAsc().stream().map(CommonDamageResponse::of).toList();
    }

    @Transactional
    public CommonDamageResponse create(CommonDamageRequest req) {
        String text = normalise(req.text());
        rejectTwins(req, text, null);
        CommonDamage d = new CommonDamage();
        d.setSortOrder(nextSortOrder());
        apply(req, d, text);
        CommonDamage saved = damages.save(d);
        log.info("Common damage {} '{}' created by {}", saved.getId(), text, currentUser.username());
        return CommonDamageResponse.of(saved);
    }

    /**
     * Open to every signed-in user, so it can only add: a known remark is returned as it is, and one the admin switched
     * off stays off. It is known in every language; a new one typed on an English or Russian screen is its own translation.
     */
    @Transactional
    public CommonDamageResponse addFromReport(ReportDamageRequest req) {
        String text = normalise(req.text());
        CommonDamage known = damages.findAllByAnyText(text).stream().findFirst().orElse(null);
        if (known == null) {
            return create(new CommonDamageRequest(text, "en".equals(req.lang()) ? text : null, "ru".equals(req.lang()) ? text : null, null, null));
        }
        if (!known.isActive()) {
            throw new ConflictException("error.damage.inactive", "Common damage " + text + " is not active", text);
        }
        return CommonDamageResponse.of(known);
    }

    @Transactional
    public CommonDamageResponse update(Long id, CommonDamageRequest req) {
        CommonDamage d = find(id);
        String text = normalise(req.text());
        rejectTwins(req, text, id);
        apply(req, d, text);
        log.info("Common damage {} '{}' updated by {}", id, text, currentUser.username());
        return CommonDamageResponse.of(d);
    }

    @Transactional
    public void delete(Long id) {
        CommonDamage d = find(id);
        damages.delete(d);
        log.info("Common damage {} '{}' deleted by {}", id, d.getText(), currentUser.username());
    }

    private CommonDamage find(Long id) {
        return damages.findById(id).orElseThrow(() -> new NotFoundException("error.damage.notFound", id));
    }

    /** No text, in any language, may belong to two remarks. */
    private void rejectTwins(CommonDamageRequest req, String main, Long id) {
        Stream.of(main, translation(req.textEn()), translation(req.textRu())).filter(Objects::nonNull).distinct().forEach(text -> {
            if (damages.findAllByAnyText(text).stream().anyMatch(d -> !d.getId().equals(id))) {
                throw new ConflictException("error.damage.exists", "Common damage " + text + " already exists", text);
            }
        });
    }

    private static void apply(CommonDamageRequest req, CommonDamage d, String text) {
        d.setText(text);
        d.setTextEn(translation(req.textEn()));
        d.setTextRu(translation(req.textRu()));
        if (req.sortOrder() != null) {
            d.setSortOrder(req.sortOrder());
        }
        if (req.active() != null) {
            d.setActive(req.active());
        }
    }

    private int nextSortOrder() {
        return damages.findFirstByOrderBySortOrderDesc().map(CommonDamage::getSortOrder).orElse(0) + 10;
    }

    /** Several damages of one item are joined with ", " in the report, so a comma inside one is not allowed. */
    private static String normalise(String text) {
        String clean = tidy(text);
        if (clean.isEmpty()) {
            throw new BusinessValidationException("error.damage.text", "The damage remark is empty");
        }
        return clean;
    }

    private static String translation(String text) {
        String clean = text == null ? "" : tidy(text);
        return clean.isEmpty() ? null : clean;
    }

    private static String tidy(String text) {
        return text.replace(',', ' ').strip().replaceAll("\\s+", " ");
    }
}
