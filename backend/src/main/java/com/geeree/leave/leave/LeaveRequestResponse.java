package com.geeree.leave.leave;

import java.time.Instant;
import java.time.LocalDate;

/** What the API returns for one request: everything both screens need, no password data. */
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
        Instant createdAt) {

    public record Person(Long id, String fullName, String email) {
    }

    static LeaveRequestResponse from(LeaveRequest r) {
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
                r.getCreatedAt());
    }
}
