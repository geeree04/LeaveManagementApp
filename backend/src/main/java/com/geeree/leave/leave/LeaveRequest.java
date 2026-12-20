package com.geeree.leave.leave;

import com.geeree.leave.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One request for time off. Business rules live in the service layer (task #6);
 * the database repeats the key ones as CHECK constraints (V1 migration).
 */
@Entity
@Table(name = "leave_request")
public class LeaveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private AppUser employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "leave_type", nullable = false, length = 20)
    private LeaveType leaveType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(length = 500)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveStatus status = LeaveStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private AppUser decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_comment", length = 500)
    private String decisionComment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic lock: if two people change the same request, the second save fails (409). */
    @Version
    @Column(nullable = false)
    private int version;

    protected LeaveRequest() {
        // for JPA
    }

    /** A new request always starts as PENDING. Rules are checked by LeaveRules before this. */
    public static LeaveRequest create(AppUser employee, LeaveType type, LocalDate start, LocalDate end, String note) {
        LeaveRequest r = new LeaveRequest();
        r.employee = employee;
        r.leaveType = type;
        r.startDate = start;
        r.endDate = end;
        r.note = note;
        r.status = LeaveStatus.PENDING;
        return r;
    }

    /** The state changes below only work from PENDING; the service turns a refusal into 409. */
    public void cancel() {
        requirePending();
        status = LeaveStatus.CANCELLED;
    }

    public void approve(AppUser manager, String comment, Instant now) {
        requirePending();
        status = LeaveStatus.APPROVED;
        decidedBy = manager;
        decidedAt = now;
        decisionComment = comment;
    }

    public void reject(AppUser manager, String comment, Instant now) {
        requirePending();
        status = LeaveStatus.REJECTED;
        decidedBy = manager;
        decidedAt = now;
        decisionComment = comment;
    }

    private void requirePending() {
        if (status != LeaveStatus.PENDING) {
            throw new IllegalStateException("Request " + id + " is already " + status);
        }
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public AppUser getEmployee() { return employee; }
    public LeaveType getLeaveType() { return leaveType; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getNote() { return note; }
    public LeaveStatus getStatus() { return status; }
    public AppUser getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecisionComment() { return decisionComment; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public int getVersion() { return version; }
}
