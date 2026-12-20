package com.geeree.leave.leave;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Leave API. Access rules (README 1.5, task #5):
 *  - signed out: 401 for everything (SecurityConfig)
 *  - EMPLOYEE: create, list and cancel their own requests only
 *  - MANAGER: list all requests, approve and reject
 * Wrong role or wrong owner gets 403.
 */
@RestController
@RequestMapping("/api/leave-requests")
public class LeaveController {

    private final LeaveService service;

    public LeaveController(LeaveService service) {
        this.service = service;
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<LeaveRequestResponse> mine(Principal me) {
        return service.mine(me.getName());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('EMPLOYEE')")
    public LeaveRequestResponse create(Principal me, @Valid @RequestBody CreateLeaveRequest body) {
        return service.create(me.getName(), body);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public LeaveRequestResponse cancel(Principal me, @PathVariable long id) {
        return service.cancel(me.getName(), id);
    }

    /** Manager list. ?status=PENDING gives the queue; no status gives everything. */
    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public List<LeaveRequestResponse> all(@RequestParam(required = false) List<LeaveStatus> status) {
        return service.forManager(status);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('MANAGER')")
    public LeaveRequestResponse approve(Principal me, @PathVariable long id,
                                        @Valid @RequestBody(required = false) DecisionRequest body) {
        return service.approve(me.getName(), id, body);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('MANAGER')")
    public LeaveRequestResponse reject(Principal me, @PathVariable long id,
                                       @Valid @RequestBody(required = false) DecisionRequest body) {
        return service.reject(me.getName(), id, body);
    }
}
