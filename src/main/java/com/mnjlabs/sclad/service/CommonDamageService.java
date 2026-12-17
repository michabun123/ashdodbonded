package com.mnjlabs.sclad.service;

import com.mnjlabs.sclad.domain.CommonDamage;
import com.mnjlabs.sclad.dto.request.CommonDamageRequest;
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
        rejectTwin(text, null);
        CommonDamage d = new CommonDamage();
        d.setSortOrder(nextSortOrder());
        apply(req, d, text);
        CommonDamage saved = damages.save(d);
        log.info("Common damage {} '{}' created by {}", saved.getId(), text, currentUser.username());
        return CommonDamageResponse.of(saved);
    }

    /**
     * Open to every signed-in user, so it can only add: a known remark is returned as it is, and one the admin switched
     * off stays off.
     */
    @Transactional
    public CommonDamageResponse addFromReport(String typed) {
        String text = normalise(typed);
        CommonDamage known = damages.findFirstByTextIgnoreCase(text).orElse(null);
        if (known == null) {
            return create(new CommonDamageRequest(text, null, null));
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
        rejectTwin(text, id);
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

    private void rejectTwin(String text, Long id) {
        damages.findFirstByTextIgnoreCase(text).filter(d -> !d.getId().equals(id)).ifPresent(d -> {
            throw new ConflictException("error.damage.exists", "Common damage " + text + " already exists", text);
        });
    }

    private static void apply(CommonDamageRequest req, CommonDamage d, String text) {
        d.setText(text);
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
        String clean = text.replace(',', ' ').strip().replaceAll("\\s+", " ");
        if (clean.isEmpty()) {
            throw new BusinessValidationException("error.damage.text", "The damage remark is empty");
        }
        return clean;
    }
}
