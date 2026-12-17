package com.mnjlabs.sclad.dto.response;

import com.mnjlabs.sclad.domain.CommonDamage;

public record CommonDamageResponse(Long id, String text, String textEn, String textRu, int sortOrder, boolean active) {

    public static CommonDamageResponse of(CommonDamage d) {
        return new CommonDamageResponse(d.getId(), d.getText(), d.getTextEn(), d.getTextRu(), d.getSortOrder(), d.isActive());
    }
}
