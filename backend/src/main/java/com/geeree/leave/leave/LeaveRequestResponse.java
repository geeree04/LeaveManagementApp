package com.geeree.leave.leave;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What the API returns for one request: everything both screens need, no password data.
 * {@code alsoOff} is only filled for the manager: other people off on overlapping dates.
 */
public record LeaveRequestResponse(
        Long id,
        Person employee,
        LeaveType leaveType,
        LocalDate startDate,
        LocalDate endDate,
        int workingDays,
        String note,
        LeaveStatus status,
        Person decidedBy,
        Instant decidedAt,
        String decisionComment,
        Instant createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<AlsoOff> alsoOff) {

    public record Person(Long id, String fullName, String email) {
    }

    /** Another employee's pending or approved request that overlaps this one. */
    public record AlsoOff(String fullName, LocalDate startDate, LocalDate endDate, LeaveStatus status) {
    }

    static LeaveRequestResponse from(LeaveRequest r) {
        return from(r, null);
    }

    static LeaveRequestResponse from(LeaveRequest r, List<AlsoOff> alsoOff) {
        return new LeaveRequestResponse(
                r.getId(),
                new Person(r.getEmployee().getId(), r.getEmployee().getFullName(), r.getEmployee().getEmail()),
                r.getLeaveType(),
                r.getStartDate(),
                r.getEndDate(),
                LeaveRules.workingDays(r.getStartDate(), r.getEndDate()),
                r.getNote(),
                r.getStatus(),
                r.getDecidedBy() == null ? null
                        : new Person(r.getDecidedBy().getId(), r.getDecidedBy().getFullName(), r.getDecidedBy().getEmail()),
                r.getDecidedAt(),
                r.getDecisionComment(),
                r.getCreatedAt(),
                alsoOff);
    }
}
