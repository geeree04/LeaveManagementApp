package com.geeree.leave.leave;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Body of POST /api/leave-requests. Field checks here; date rules in LeaveRules. */
public record CreateLeaveRequest(
        @NotNull(message = "Choose a leave type.") LeaveType leaveType,
        @NotNull(message = "Choose a start date.") LocalDate startDate,
        @NotNull(message = "Choose an end date.") LocalDate endDate,
        @Size(max = 500, message = "The note can be at most 500 characters.") String note) {
}
