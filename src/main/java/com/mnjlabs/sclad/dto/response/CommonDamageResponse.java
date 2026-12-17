package com.mnjlabs.sclad.dto.response;

import com.mnjlabs.sclad.domain.CommonDamage;

public record CommonDamageResponse(Long id, String text, int sortOrder, boolean active) {

    public static CommonDamageResponse of(CommonDamage d) {
        return new CommonDamageResponse(d.getId(), d.getText(), d.getSortOrder(), d.isActive());
    }
}
