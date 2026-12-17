package com.mnjlabs.sclad.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A damage remark that is used often ("קרטון קרוע"). Reports keep plain text, not a link to it. */
@Entity
@Table(name = "common_damage")
public class CommonDamage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 200)
    private String text;            // the main text, shown when there is no translation

    @Column(name = "text_en", length = 200)
    private String textEn;          // shown on English screens

    @Column(name = "text_ru", length = 200)
    private String textRu;          // shown on Russian screens

    @Column(nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public String getTextEn() { return textEn; }
    public void setTextEn(String textEn) { this.textEn = textEn; }
    public String getTextRu() { return textRu; }
    public void setTextRu(String textRu) { this.textRu = textRu; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
