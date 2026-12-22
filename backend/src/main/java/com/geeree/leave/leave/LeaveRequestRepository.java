package com.geeree.leave.leave;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /**
     * One employee's requests: leave that hasn't ended yet first, soonest first day at the top,
     * then past leave, most recent first. Fetches people in the same query.
     */
    @Query("""
            select r from LeaveRequest r
            join fetch r.employee left join fetch r.decidedBy
            where r.employee.id = :employeeId
            order by case when r.endDate >= :today then 0 else 1 end,
                     case when r.endDate >= :today then r.startDate end asc,
                     r.startDate desc, r.id desc""")
    List<LeaveRequest> findMine(Long employeeId, LocalDate today);

    /** Manager view: by status, oldest submitted first (a fair queue). */
    @Query("""
            select r from LeaveRequest r
            join fetch r.employee left join fetch r.decidedBy
            where r.status in :statuses
            order by r.createdAt asc, r.id asc""")
    List<LeaveRequest> findByStatuses(Collection<LeaveStatus> statuses);

    @Query("""
            select r from LeaveRequest r
            join fetch r.employee left join fetch r.decidedBy
            where r.id = :id""")
    Optional<LeaveRequest> findWithPeople(Long id);

    /** True if the employee already has a pending or approved request touching these dates. */
    @Query("""
            select count(r) > 0 from LeaveRequest r
            where r.employee.id = :employeeId
              and r.status in (com.geeree.leave.leave.LeaveStatus.PENDING, com.geeree.leave.leave.LeaveStatus.APPROVED)
              and r.startDate <= :end and r.endDate >= :start""")
    boolean overlapsActive(Long employeeId, LocalDate start, LocalDate end);

    /** Everyone's pending or approved requests touching a date range, with the employee loaded. */
    @Query("""
            select r from LeaveRequest r
            join fetch r.employee
            where r.status in (com.geeree.leave.leave.LeaveStatus.PENDING, com.geeree.leave.leave.LeaveStatus.APPROVED)
              and r.startDate <= :to and r.endDate >= :from
            order by r.startDate asc, r.id asc""")
    List<LeaveRequest> findActiveBetween(LocalDate from, LocalDate to);
}
