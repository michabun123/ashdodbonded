package com.mnjlabs.sclad.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * One "TALLY REPORT" sheet: the header (vessel, container, seals...), the package lines,
 * damage/quantity remarks and the closing footer (times, signature, yes/no checks).
 */
@Entity
@Table(name = "tally_report")
public class TallyReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReportStatus status = ReportStatus.DRAFT;

    // דף __/__
    private Integer pageNumber;
    private Integer pageCount;

    // ----- header -----
    private String vesselName;          // אוניה
    private String workManager;         // מנהל עבודה
    private String containerNumber;     // מס' מכולה
    private String storekeeperName;     // שם מחסנאי
    private String containerSize;       // גודל מכולה
    private String customer;            // לקוח
    private String forkliftOperators;   // מלגזן/ים
    private String seal1;               // סגר 1
    private String seal2;               // סגר 2
    private String workers;             // פועלים
    private String manifest;            // מצהר
    private String gush;                // גוש
    private LocalDate unloadingDate;    // תאריך פריקה

    // ----- footer -----
    private LocalTime startTime;        // שעת התחלה
    private LocalTime endTime;          // שעת סיום
    private String signature;           // חתימה
    private Boolean cleaningDone;       // בוצע ניקיון
    private String closedByName;        // סגירת טאלי: שם
    private LocalDate closedDate;       // תאריך
    private Boolean hazmatLabelsRemoved;// הוסרו מדבקות חומ"ס
    private Boolean weighed;            // משקל
    private Boolean sorted;             // מיון

    @Column(length = 1000)
    private String closingNote;         // written when the tally was closed, sent to the office

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<TallyLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<TallyRemark> remarks = new ArrayList<>();

    /** The SHEET TALLY this report was filled from; null for a report started by hand. */
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "sheet_id")
    private SheetTally sheet;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column(updatable = false, length = 50)
    private String createdBy;

    @Column(length = 50)
    private String updatedBy;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    /**
     * Merges lines by line number: existing rows are updated in place, missing ones removed, new ones added.
     * (Clear-and-re-add would hit the (report_id, line_no) unique key because Hibernate flushes inserts before deletes.)
     */
    public void replaceLines(List<TallyLine> newLines) {
        java.util.Map<Integer, TallyLine> incoming = new java.util.LinkedHashMap<>();
        newLines.forEach(l -> incoming.put(l.getLineNo(), l));
        lines.removeIf(existing -> !incoming.containsKey(existing.getLineNo()));
        lines.forEach(existing -> existing.copyFrom(incoming.remove(existing.getLineNo())));
        incoming.values().forEach(l -> {
            l.setReport(this);
            lines.add(l);
        });
    }

    public void replaceRemarks(List<TallyRemark> newRemarks) {
        remarks.clear();
        newRemarks.forEach(r -> {
            r.setReport(this);
            remarks.add(r);
        });
    }

    public String getClosingNote() { return closingNote; }
    public void setClosingNote(String closingNote) { this.closingNote = closingNote; }

    public boolean isClosed() {
        return status == ReportStatus.CLOSED;
    }

    // ----- getters / setters -----
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public SheetTally getSheet() { return sheet; }
    public void setSheet(SheetTally sheet) { this.sheet = sheet; }
    public Long getVersion() { return version; }
    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }
    public ReportStatus getStatus() { return status; }
    public void setStatus(ReportStatus status) { this.status = status; }
    public Integer getPageNumber() { return pageNumber; }
    public void setPageNumber(Integer pageNumber) { this.pageNumber = pageNumber; }
    public Integer getPageCount() { return pageCount; }
    public void setPageCount(Integer pageCount) { this.pageCount = pageCount; }
    public String getVesselName() { return vesselName; }
    public void setVesselName(String vesselName) { this.vesselName = vesselName; }
    public String getWorkManager() { return workManager; }
    public void setWorkManager(String workManager) { this.workManager = workManager; }
    public String getContainerNumber() { return containerNumber; }
    public void setContainerNumber(String containerNumber) { this.containerNumber = containerNumber; }
    public String getStorekeeperName() { return storekeeperName; }
    public void setStorekeeperName(String storekeeperName) { this.storekeeperName = storekeeperName; }
    public String getContainerSize() { return containerSize; }
    public void setContainerSize(String containerSize) { this.containerSize = containerSize; }
    public String getCustomer() { return customer; }
    public void setCustomer(String customer) { this.customer = customer; }
    public String getForkliftOperators() { return forkliftOperators; }
    public void setForkliftOperators(String forkliftOperators) { this.forkliftOperators = forkliftOperators; }
    public String getSeal1() { return seal1; }
    public void setSeal1(String seal1) { this.seal1 = seal1; }
    public String getSeal2() { return seal2; }
    public void setSeal2(String seal2) { this.seal2 = seal2; }
    public String getWorkers() { return workers; }
    public void setWorkers(String workers) { this.workers = workers; }
    public String getManifest() { return manifest; }
    public void setManifest(String manifest) { this.manifest = manifest; }
    public String getGush() { return gush; }
    public void setGush(String gush) { this.gush = gush; }
    public LocalDate getUnloadingDate() { return unloadingDate; }
    public void setUnloadingDate(LocalDate unloadingDate) { this.unloadingDate = unloadingDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
    public Boolean getCleaningDone() { return cleaningDone; }
    public void setCleaningDone(Boolean cleaningDone) { this.cleaningDone = cleaningDone; }
    public String getClosedByName() { return closedByName; }
    public void setClosedByName(String closedByName) { this.closedByName = closedByName; }
    public LocalDate getClosedDate() { return closedDate; }
    public void setClosedDate(LocalDate closedDate) { this.closedDate = closedDate; }
    public Boolean getHazmatLabelsRemoved() { return hazmatLabelsRemoved; }
    public void setHazmatLabelsRemoved(Boolean hazmatLabelsRemoved) { this.hazmatLabelsRemoved = hazmatLabelsRemoved; }
    public Boolean getWeighed() { return weighed; }
    public void setWeighed(Boolean weighed) { this.weighed = weighed; }
    public Boolean getSorted() { return sorted; }
    public void setSorted(Boolean sorted) { this.sorted = sorted; }
    public List<TallyLine> getLines() { return lines; }
    public List<TallyRemark> getRemarks() { return remarks; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}
