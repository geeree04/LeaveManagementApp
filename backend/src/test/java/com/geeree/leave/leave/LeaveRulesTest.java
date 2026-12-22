package com.geeree.leave.leave;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Unit tests for the date rules (README 1.5). "Today" is Wednesday 5 June 2030. */
class LeaveRulesTest {

    static final LocalDate TODAY = LocalDate.of(2030, 6, 5);      // Wednesday
    static final LocalDate MONDAY = LocalDate.of(2030, 6, 10);
    static final LocalDate SATURDAY = LocalDate.of(2030, 6, 8);

    @Test
    void validFutureRequestHasNoErrors() {
        assertThat(LeaveRules.checkDates(LeaveType.ANNUAL, MONDAY, MONDAY.plusDays(4), TODAY)).isEmpty();
    }

    @Test
    void startingTodayIsAllowed() {
        assertThat(LeaveRules.checkDates(LeaveType.ANNUAL, TODAY, TODAY, TODAY)).isEmpty();
    }

    @Test
    void endBeforeStartIsRefused() {
        assertThat(LeaveRules.checkDates(LeaveType.ANNUAL, MONDAY, MONDAY.minusDays(1), TODAY)).containsKey("endDate");
    }

    @Test
    void annualAndOtherCannotStartInThePast() {
        assertThat(LeaveRules.checkDates(LeaveType.ANNUAL, TODAY.minusDays(1), TODAY, TODAY)).containsKey("startDate");
        assertThat(LeaveRules.checkDates(LeaveType.OTHER, TODAY.minusDays(1), TODAY, TODAY)).containsKey("startDate");
    }

    @Test
    void sickLeaveCanBeBackdatedUpTo30Days() {
        assertThat(LeaveRules.checkDates(LeaveType.SICK, TODAY.minusDays(30), TODAY.minusDays(30), TODAY)).isEmpty();
        assertThat(LeaveRules.checkDates(LeaveType.SICK, TODAY.minusDays(31), TODAY.minusDays(30), TODAY)).containsKey("startDate");
    }

    @Test
    void sickLeaveBookedAheadNeedsANote() {
        assertThat(LeaveRules.checkNote(LeaveType.SICK, TODAY.plusDays(1), null, TODAY)).contains("note");
        assertThat(LeaveRules.checkNote(LeaveType.SICK, MONDAY, "   ", TODAY)).isNotNull();
        assertThat(LeaveRules.checkNote(LeaveType.SICK, MONDAY, "Medical certificate for knee surgery", TODAY)).isNull();
    }

    @Test
    void noteStaysOptionalForSickLeaveFromTodayOrEarlierAndForOtherTypes() {
        assertThat(LeaveRules.checkNote(LeaveType.SICK, TODAY, null, TODAY)).isNull();
        assertThat(LeaveRules.checkNote(LeaveType.SICK, TODAY.minusDays(3), null, TODAY)).isNull();
        assertThat(LeaveRules.checkNote(LeaveType.ANNUAL, MONDAY, null, TODAY)).isNull();
        assertThat(LeaveRules.checkNote(LeaveType.OTHER, MONDAY, " ", TODAY)).isNull();
    }

    @Test
    void weekendOnlyRequestIsRefused() {
        assertThat(LeaveRules.checkDates(LeaveType.ANNUAL, SATURDAY, SATURDAY.plusDays(1), TODAY)).containsKey("endDate");
    }

    @Test
    void workingDaysSkipWeekends() {
        assertThat(LeaveRules.workingDays(MONDAY, MONDAY.plusDays(4))).isEqualTo(5);   // Mon-Fri
        assertThat(LeaveRules.workingDays(MONDAY, MONDAY.plusDays(7))).isEqualTo(6);   // Mon-next Mon
        assertThat(LeaveRules.workingDays(SATURDAY, SATURDAY.plusDays(1))).isZero();   // Sat-Sun
        assertThat(LeaveRules.workingDays(MONDAY, MONDAY)).isEqualTo(1);
    }
}
