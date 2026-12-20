package com.geeree.leave.leave;

/** PENDING is the only state that can change; the other three are final (README 1.5). */
public enum LeaveStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED
}
