package com.mnjlabs.sclad.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One numbered row of the package table: package type, marks &amp; numbers, the per-load counts
 * ("כמות אריזה" columns) and the number of terminal pallets/cages. Each count column is typed by
 * hand — loads of the same package type differ (one pallet 32, the next 34).
 */
@Entity
@Table(name = "tally_line")
public class TallyLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private TallyReport report;

    @Column(nullable = false)
    private int lineNo;                 // מספר סידורי

    private String packageType;         // סוג אריזה: CASE / PAL / CAGE ...
    private String marks;               // סימנים ומספרים

    @Convert(converter = CountsConverter.class)
    @Column(name = "counts", length = 1000)
    private List<Integer> counts = new ArrayList<>();

    private Integer pallets;            // משטחי מסוף / כלובים

    @Column(length = 500)
    private String note;                // הערה לפריט

    @Column(nullable = false)
    private boolean approved;           // an employee confirmed that the item is complete
    @Column(length = 100)
    private String approvedBy;
    private Instant approvedAt;

    @Column(nullable = false)
    private boolean issue;              // an employee recorded a problem; the note says what it is

    private Integer labelsPrinted;      // the count labels (one per pallet) were printed for; valid only while it is the same

    @Column(nullable = false)
    private boolean partialDone;        // finished with less than declared; the note says why

    /** סה"כ of the row — the sum of all count columns. */
    public int total() {
        return counts.stream().filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
    }

    /** Number of filled count columns (loads). */
    public int loads() {
        return (int) counts.stream().filter(Objects::nonNull).count();
    }

    public List<Integer> getCounts() {
        return new ArrayList<>(counts);
    }

    /** Keeps column positions; drops empty columns at the end. */
    public void setCounts(List<Integer> newCounts) {
        List<Integer> list = newCounts == null ? new ArrayList<>() : new ArrayList<>(newCounts);
        while (!list.isEmpty() && list.get(list.size() - 1) == null) {
            list.remove(list.size() - 1);
        }
        this.counts = list;
    }

    void copyFrom(TallyLine other) {
        this.packageType = other.packageType;
        this.marks = other.marks;
        setCounts(other.counts);
        this.pallets = other.pallets;
        this.note = other.note;
        this.approved = other.approved;         // who and when: see approveBy
        this.issue = other.issue;
        this.partialDone = other.partialDone;
        if (other.labelsPrinted != null) {      // an app opened before this release does not send it
            this.labelsPrinted = other.labelsPrinted;
        }
    }

    /** Labels were printed for the present count. */
    public boolean hasLabels() {
        return labelsPrinted != null && labelsPrinted == total();
    }

    /** Records who approved the item (or finished it partially), once; without an approval there is no name either. */
    public void approveBy(String username, Instant now) {
        if (!approved && !partialDone) {
            approvedBy = null;
            approvedAt = null;
        } else if (approvedBy == null) {
            approvedBy = username;
            approvedAt = now;
        }
    }

    public Long getId() { return id; }
    public TallyReport getReport() { return report; }
    void setReport(TallyReport report) { this.report = report; }
    public int getLineNo() { return lineNo; }
    public void setLineNo(int lineNo) { this.lineNo = lineNo; }
    public String getPackageType() { return packageType; }
    public void setPackageType(String packageType) { this.packageType = packageType; }
    public String getMarks() { return marks; }
    public void setMarks(String marks) { this.marks = marks; }
    public Integer getPallets() { return pallets; }
    public void setPallets(Integer pallets) { this.pallets = pallets; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }
    public boolean isIssue() { return issue; }
    public void setIssue(boolean issue) { this.issue = issue; }
    public Integer getLabelsPrinted() { return labelsPrinted; }
    public void setLabelsPrinted(Integer labelsPrinted) { this.labelsPrinted = labelsPrinted; }
    public boolean isPartialDone() { return partialDone; }
    public void setPartialDone(boolean partialDone) { this.partialDone = partialDone; }
    public String getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
}
