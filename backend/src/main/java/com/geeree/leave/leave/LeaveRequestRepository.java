package com.geeree.leave.leave;

import org.springframework.data.jpa.repository.JpaRepository;

/** Queries for the leave API are added in task #6. */
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
}
