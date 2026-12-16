package com.mnjlabs.sclad.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One setting the admin changes in the app, without a restart. */
@Entity
@Table(name = "app_setting")
public class AppSetting {

    @Id
    @Column(length = 50)
    private String name;

    @Column(name = "setting_value", length = 500)
    private String value;

    protected AppSetting() {
    }

    public AppSetting(String name, String value) {
        this.name = name;
        this.value = value;
    }

    public String getName() { return name; }
    public String getValue() { return value; }
}
