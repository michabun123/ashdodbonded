package com.mnjlabs.sclad.repository;

import com.mnjlabs.sclad.domain.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
