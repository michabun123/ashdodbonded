package com.mnjlabs.sclad.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** One declared cargo item of the sheet: consignee, marks, goods, declared quantity, weight and volume. */
@Entity
@Table(name = "sheet_item")
public class SheetItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sheet_id", nullable = false)
    private SheetTally sheet;

    private int lineNo;
    private String itemRef;
    private String forwarder;
    private String marks;
    private int declared;
    private String packageCode;
    private BigDecimal weightKg;
    @Column(name = "volume_m3")
    private BigDecimal volumeM3;
    private String goods;
    private String consignee;
    private Integer cages;
    private Integer pallets;
    private String location;
    private String locationNotes;

    public Long getId() { return id; }
    void setSheet(SheetTally sheet) { this.sheet = sheet; }
    public int getLineNo() { return lineNo; }
    public void setLineNo(int lineNo) { this.lineNo = lineNo; }
    public String getItemRef() { return itemRef; }
    public void setItemRef(String itemRef) { this.itemRef = itemRef; }
    public String getForwarder() { return forwarder; }
    public void setForwarder(String forwarder) { this.forwarder = forwarder; }
    public String getMarks() { return marks; }
    public void setMarks(String marks) { this.marks = marks; }
    public int getDeclared() { return declared; }
    public void setDeclared(int declared) { this.declared = declared; }
    public String getPackageCode() { return packageCode; }
    public void setPackageCode(String packageCode) { this.packageCode = packageCode; }
    public BigDecimal getWeightKg() { return weightKg; }
    public void setWeightKg(BigDecimal weightKg) { this.weightKg = weightKg; }
    public BigDecimal getVolumeM3() { return volumeM3; }
    public void setVolumeM3(BigDecimal volumeM3) { this.volumeM3 = volumeM3; }
    public String getGoods() { return goods; }
    public void setGoods(String goods) { this.goods = goods; }
    public String getConsignee() { return consignee; }
    public void setConsignee(String consignee) { this.consignee = consignee; }
    public Integer getCages() { return cages; }
    public void setCages(Integer cages) { this.cages = cages; }
    public Integer getPallets() { return pallets; }
    public void setPallets(Integer pallets) { this.pallets = pallets; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getLocationNotes() { return locationNotes; }
    public void setLocationNotes(String locationNotes) { this.locationNotes = locationNotes; }
}
