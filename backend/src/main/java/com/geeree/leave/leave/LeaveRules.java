package com.geeree.leave.leave;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The date rules for a new request (README 1.5), kept free of Spring and the database
 * so they can be unit-tested with any "today".
 */
public final class LeaveRules {

    /** Sick leave is often reported late, so it may start up to this many days in the past. */
    public static final int SICK_BACKDATE_DAYS = 30;

    private LeaveRules() {
    }

    /** Returns field name to message for every broken rule; empty means the dates are valid. */
    public static Map<String, String> checkDates(LeaveType type, LocalDate start, LocalDate end, LocalDate today) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (start == null || end == null || type == null) {
            return errors; // missing fields are reported by bean validation
        }
        if (end.isBefore(start)) {
            errors.put("endDate", "End date can't be before the start date.");
            return errors;
        }
        if (type == LeaveType.SICK) {
            LocalDate earliest = today.minusDays(SICK_BACKDATE_DAYS);
            if (start.isBefore(earliest)) {
                errors.put("startDate", "Sick leave can start at most " + SICK_BACKDATE_DAYS + " days ago.");
            }
        } else if (start.isBefore(today)) {
            errors.put("startDate", "Start date can't be in the past (only sick leave can be backdated).");
        }
        if (workingDays(start, end) == 0) {
            errors.put("endDate", "The request must include at least one working day (Monday to Friday).");
        }
        return errors;
    }

    /**
     * Sick leave booked ahead (starting after today) must say what backs it, such as a medical
     * certificate or doctor's note, because the manager checks it before approving. Returns the
     * message, or null when the note is fine. A note of only spaces counts as no note.
     */
    public static String checkNote(LeaveType type, LocalDate start, String note, LocalDate today) {
        if (type == LeaveType.SICK && start != null && start.isAfter(today) && (note == null || note.isBlank())) {
            return "Sick leave booked ahead needs a note, for example the medical certificate or doctor's note.";
        }
        return null;
    }

    /** Monday to Friday between start and end, both included. Public holidays are not handled. */
    public static int workingDays(LocalDate start, LocalDate end) {
        int days = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days++;
            }
        }
        return days;
    }
}
