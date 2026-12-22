package com.geeree.leave.leave;

import com.geeree.leave.error.ApiException;
import com.geeree.leave.user.AppUser;
import com.geeree.leave.user.AppUserRepository;
import com.geeree.leave.user.Role;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leave rules and access rules (README 1.5). The controller checks the role;
 * this class checks ownership and state, so the rules hold whatever calls it.
 */
@Service
@Transactional
public class LeaveService {

    private final LeaveRequestRepository requests;
    private final AppUserRepository users;
    private final Clock clock;

    public LeaveService(LeaveRequestRepository requests, AppUserRepository users, Clock clock) {
        this.requests = requests;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<LeaveRequestResponse> mine(String email) {
        return requests.findMine(user(email).getId(), LocalDate.now(clock)).stream().map(LeaveRequestResponse::from).toList();
    }

    public LeaveRequestResponse create(String email, CreateLeaveRequest in) {
        AppUser employee = user(email);
        requireRole(employee, Role.EMPLOYEE, "Only employees can request leave.");

        LocalDate today = LocalDate.now(clock);
        Map<String, String> errors = LeaveRules.checkDates(in.leaveType(), in.startDate(), in.endDate(), today);
        String noteError = LeaveRules.checkNote(in.leaveType(), in.startDate(), in.note(), today);
        if (noteError != null) {
            errors.put("note", noteError);
        }
        if (!errors.isEmpty()) {
            throw ApiException.invalid(errors);
        }
        if (requests.overlapsActive(employee.getId(), in.startDate(), in.endDate())) {
            throw ApiException.conflict("These dates overlap one of your pending or approved requests.");
        }
        String note = blankToNull(in.note());
        return LeaveRequestResponse.from(requests.save(
                LeaveRequest.create(employee, in.leaveType(), in.startDate(), in.endDate(), note)));
    }

    public LeaveRequestResponse cancel(String email, long id) {
        AppUser employee = user(email);
        LeaveRequest r = find(id);
        if (!r.getEmployee().getId().equals(employee.getId())) {
            throw ApiException.forbidden("You can only cancel your own requests.");
        }
        requirePending(r);
        r.cancel();
        return LeaveRequestResponse.from(requests.saveAndFlush(r));
    }

    @Transactional(readOnly = true)
    public List<LeaveRequestResponse> forManager(List<LeaveStatus> statuses) {
        var wanted = statuses == null || statuses.isEmpty()
                ? EnumSet.allOf(LeaveStatus.class) : EnumSet.copyOf(statuses);
        List<LeaveRequest> list = requests.findByStatuses(wanted);
        if (list.isEmpty()) {
            return List.of();
        }
        // Who else is off: one extra query for the whole date range of the list, then matched in
        // memory, so the number of queries doesn't grow with the number of requests (no N+1).
        LocalDate from = list.stream().map(LeaveRequest::getStartDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate to = list.stream().map(LeaveRequest::getEndDate).max(LocalDate::compareTo).orElseThrow();
        List<LeaveRequest> active = requests.findActiveBetween(from, to);
        return list.stream().map(r -> LeaveRequestResponse.from(r, alsoOff(r, active))).toList();
    }

    /** Other employees' pending or approved requests that overlap {@code r}. */
    private static List<LeaveRequestResponse.AlsoOff> alsoOff(LeaveRequest r, List<LeaveRequest> active) {
        return active.stream()
                .filter(o -> !o.getEmployee().getId().equals(r.getEmployee().getId()))
                .filter(o -> !o.getStartDate().isAfter(r.getEndDate()) && !o.getEndDate().isBefore(r.getStartDate()))
                .map(o -> new LeaveRequestResponse.AlsoOff(
                        o.getEmployee().getFullName(), o.getStartDate(), o.getEndDate(), o.getStatus()))
                .toList();
    }

    public LeaveRequestResponse approve(String email, long id, DecisionRequest in) {
        AppUser manager = user(email);
        LeaveRequest r = find(id);
        requirePending(r);
        r.approve(manager, blankToNull(in == null ? null : in.comment()), clock.instant());
        return LeaveRequestResponse.from(requests.saveAndFlush(r));
    }

    public LeaveRequestResponse reject(String email, long id, DecisionRequest in) {
        AppUser manager = user(email);
        String comment = blankToNull(in == null ? null : in.comment());
        if (comment == null) {
            throw ApiException.invalid(Map.of("comment", "Please say why the request is rejected."));
        }
        LeaveRequest r = find(id);
        requirePending(r);
        r.reject(manager, comment, clock.instant());
        return LeaveRequestResponse.from(requests.saveAndFlush(r));
    }

    private AppUser user(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.forbidden("Unknown user."));
    }

    private LeaveRequest find(long id) {
        return requests.findWithPeople(id).orElseThrow(() -> ApiException.notFound("Leave request " + id + " was not found."));
    }

    private static void requireRole(AppUser user, Role role, String message) {
        if (user.getRole() != role) {
            throw ApiException.forbidden(message);
        }
    }

    /** First action wins: once a request is decided or cancelled, later actions get 409. */
    private static void requirePending(LeaveRequest r) {
        if (r.getStatus() != LeaveStatus.PENDING) {
            throw ApiException.conflict("This request is already " + r.getStatus().name().toLowerCase()
                    + ". Refresh to see its current status.");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
