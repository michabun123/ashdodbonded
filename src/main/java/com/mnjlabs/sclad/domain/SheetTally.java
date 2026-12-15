package com.mnjlabs.sclad.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The "SHEET TALLY" paper: what the documents declare is inside the container. It belongs to one {@link TallyReport};
 * item N of the sheet is line N of the report, and the counted quantity is always read from that line.
 */
@Entity
@Table(name = "sheet_tally")
public class SheetTally {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String containerNumber;   // מכולה
    private String containerLength;   // אורך
    private String manifest;   // מצהר
    private String internalFile;   // תיק פנימי
    private String agentDeal;   // עסקת סוכן אוניה
    private String vesselName;   // אניה
    private String voyage;
    private String loadingPort;   // נמל טעינה
    private String shipAgent;   // סוכן אוניה
    private String mainForwarder;   // משלח ראשי
    private String declaredSeal;   // סגר מוצהר
    private BigDecimal declaredWeightKg;   // משקל
    private String barcode;   // as printed under the bars
    private LocalDateTime printedAt;   // מועד הדפסה

    @OneToMany(mappedBy = "sheet", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<SheetItem> items = new ArrayList<>();

    public void addItem(SheetItem item) {
        item.setSheet(this);
        items.add(item);
    }

    public Long getId() { return id; }
    public List<SheetItem> getItems() { return items; }
    public String getContainerNumber() { return containerNumber; }
    public void setContainerNumber(String containerNumber) { this.containerNumber = containerNumber; }
    public String getContainerLength() { return containerLength; }
    public void setContainerLength(String containerLength) { this.containerLength = containerLength; }
    public String getManifest() { return manifest; }
    public void setManifest(String manifest) { this.manifest = manifest; }
    public String getInternalFile() { return internalFile; }
    public void setInternalFile(String internalFile) { this.internalFile = internalFile; }
    public String getAgentDeal() { return agentDeal; }
    public void setAgentDeal(String agentDeal) { this.agentDeal = agentDeal; }
    public String getVesselName() { return vesselName; }
    public void setVesselName(String vesselName) { this.vesselName = vesselName; }
    public String getVoyage() { return voyage; }
    public void setVoyage(String voyage) { this.voyage = voyage; }
    public String getLoadingPort() { return loadingPort; }
    public void setLoadingPort(String loadingPort) { this.loadingPort = loadingPort; }
    public String getShipAgent() { return shipAgent; }
    public void setShipAgent(String shipAgent) { this.shipAgent = shipAgent; }
    public String getMainForwarder() { return mainForwarder; }
    public void setMainForwarder(String mainForwarder) { this.mainForwarder = mainForwarder; }
    public String getDeclaredSeal() { return declaredSeal; }
    public void setDeclaredSeal(String declaredSeal) { this.declaredSeal = declaredSeal; }
    public BigDecimal getDeclaredWeightKg() { return declaredWeightKg; }
    public void setDeclaredWeightKg(BigDecimal declaredWeightKg) { this.declaredWeightKg = declaredWeightKg; }
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode; }
    public LocalDateTime getPrintedAt() { return printedAt; }
    public void setPrintedAt(LocalDateTime printedAt) { this.printedAt = printedAt; }
}
