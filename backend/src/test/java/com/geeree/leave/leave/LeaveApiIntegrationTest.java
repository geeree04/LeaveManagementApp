package com.geeree.leave.leave;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tasks #5 and #6: access rules and leave rules through the real API and a real database.
 * Each test runs in a transaction that is rolled back, so tests don't affect each other.
 * "Today" is fixed to Wednesday 5 June 2030 (Mauritius time); Monday 10 June is used as a base.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestcontainersConfiguration.class, LeaveApiIntegrationTest.FixedClock.class})
class LeaveApiIntegrationTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2030-06-05T08:00:00Z"), ZoneId.of("Indian/Mauritius"));
        }
    }

    static final RequestPostProcessor ALICE = user("alice.employee@example.test").roles("EMPLOYEE");
    static final RequestPostProcessor BOB = user("bob.employee@example.test").roles("EMPLOYEE");
    static final RequestPostProcessor MARIA = user("maria.manager@example.test").roles("MANAGER");

    @Autowired
    MockMvc mvc;

    // ---------- access rules (task #5) ----------

    @Test
    void signedOutCannotUseTheLeaveApi() throws Exception {
        mvc.perform(get("/api/leave-requests/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/leave-requests")).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/leave-requests"), annual("2030-06-10", "2030-06-11"))).andExpect(status().isUnauthorized());
    }

    @Test
    void employeeCannotUseManagerActions() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(get("/api/leave-requests").with(ALICE)).andExpect(status().isForbidden());
        mvc.perform(post("/api/leave-requests/" + id + "/approve").with(ALICE).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/leave-requests/" + id + "/reject").with(ALICE), "{\"comment\":\"no\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCannotRequestLeave() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(MARIA), annual("2030-06-10", "2030-06-11")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/leave-requests/mine").with(MARIA)).andExpect(status().isForbidden());
    }

    @Test
    void employeeCannotCancelSomeoneElsesRequest() throws Exception {
        long alices = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(post("/api/leave-requests/" + alices + "/cancel").with(BOB).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeeOnlySeesTheirOwnRequests() throws Exception {
        create(ALICE, annual("2030-06-10", "2030-06-11"));
        create(BOB, annual("2030-06-12", "2030-06-12"));
        mvc.perform(get("/api/leave-requests/mine").with(BOB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].employee.email", everyItem(is("bob.employee@example.test"))));
    }

    @Test
    void changesWithoutCsrfTokenAreRefused() throws Exception {
        mvc.perform(post("/api/leave-requests").with(ALICE).contentType(MediaType.APPLICATION_JSON)
                        .content(annual("2030-06-10", "2030-06-11")))
                .andExpect(status().isForbidden());
    }

    // ---------- creating requests (task #6) ----------

    @Test
    void validRequestIsSavedAsPendingWithWorkingDays() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE),
                        "{\"leaveType\":\"ANNUAL\",\"startDate\":\"2030-06-10\",\"endDate\":\"2030-06-16\",\"note\":\"  Trip  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.workingDays").value(5))
                .andExpect(jsonPath("$.note").value("Trip"))
                .andExpect(jsonPath("$.employee.email").value("alice.employee@example.test"));
    }

    @Test
    void endBeforeStartIsRefused() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE), annual("2030-06-12", "2030-06-11")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endDate").exists());
    }

    @Test
    void annualLeaveInThePastIsRefusedButRecentSickLeaveIsAccepted() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE), annual("2030-06-03", "2030-06-04")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startDate").exists());
        mvc.perform(json(post("/api/leave-requests").with(ALICE), body("SICK", "2030-05-27", "2030-05-28")))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/api/leave-requests").with(ALICE), body("SICK", "2030-05-03", "2030-05-03")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void futureSickLeaveNeedsANoteButTodaysDoesNot() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE), body("SICK", "2030-06-10", "2030-06-11")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.note").exists());
        mvc.perform(json(post("/api/leave-requests").with(ALICE),
                        "{\"leaveType\":\"SICK\",\"startDate\":\"2030-06-10\",\"endDate\":\"2030-06-11\",\"note\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.note").exists());
        mvc.perform(json(post("/api/leave-requests").with(ALICE),
                        "{\"leaveType\":\"SICK\",\"startDate\":\"2030-06-10\",\"endDate\":\"2030-06-11\",\"note\":\"Medical certificate attached to HR\"}"))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/api/leave-requests").with(ALICE), body("SICK", "2030-06-05", "2030-06-05")))
                .andExpect(status().isCreated());
    }

    @Test
    void weekendOnlyRequestIsRefused() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE), annual("2030-06-08", "2030-06-09")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endDate").exists());
    }

    @Test
    void missingFieldsAndLongNoteAreRefused() throws Exception {
        mvc.perform(json(post("/api/leave-requests").with(ALICE), "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.leaveType").exists())
                .andExpect(jsonPath("$.errors.startDate").exists())
                .andExpect(jsonPath("$.errors.endDate").exists());
        mvc.perform(json(post("/api/leave-requests").with(ALICE),
                        "{\"leaveType\":\"ANNUAL\",\"startDate\":\"2030-06-10\",\"endDate\":\"2030-06-10\",\"note\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.note").exists());
        mvc.perform(json(post("/api/leave-requests").with(ALICE), "{\"leaveType\":\"HOLIDAY\",\"startDate\":\"2030-06-10\",\"endDate\":\"2030-06-10\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void overlappingOwnActiveRequestIsRefusedButOtherPeopleAreNotAffected() throws Exception {
        create(ALICE, annual("2030-06-10", "2030-06-14"));
        mvc.perform(json(post("/api/leave-requests").with(ALICE), annual("2030-06-14", "2030-06-18")))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/leave-requests").with(BOB), annual("2030-06-10", "2030-06-14")))
                .andExpect(status().isCreated());
    }

    // ---------- decisions and state changes (task #6) ----------

    @Test
    void approvalIsSavedWithWhoAndWhenAndTheEmployeeSeesIt() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(json(post("/api/leave-requests/" + id + "/approve").with(MARIA), "{\"comment\":\"Enjoy\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy.email").value("maria.manager@example.test"))
                .andExpect(jsonPath("$.decidedAt").value("2030-06-05T08:00:00Z"));
        mvc.perform(get("/api/leave-requests/mine").with(ALICE))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].status").value(hasItem("APPROVED")))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].decisionComment").value(hasItem("Enjoy")));
    }

    @Test
    void approvingWithoutABodyWorks() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(post("/api/leave-requests/" + id + "/approve").with(MARIA).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void rejectionNeedsAComment() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(post("/api/leave-requests/" + id + "/reject").with(MARIA).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.comment").exists());
        mvc.perform(json(post("/api/leave-requests/" + id + "/reject").with(MARIA), "{\"comment\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/leave-requests/" + id + "/reject").with(MARIA), "{\"comment\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/leave-requests/" + id + "/reject").with(MARIA), "{\"comment\":\"Busy week\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decisionComment").value("Busy week"));
    }

    @Test
    void firstActionWinsAndLaterActionsGet409() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(post("/api/leave-requests/" + id + "/approve").with(MARIA).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/leave-requests/" + id + "/approve").with(MARIA).with(csrf())).andExpect(status().isConflict());
        mvc.perform(json(post("/api/leave-requests/" + id + "/reject").with(MARIA), "{\"comment\":\"x\"}")).andExpect(status().isConflict());
        mvc.perform(post("/api/leave-requests/" + id + "/cancel").with(ALICE).with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void cancelledRequestCannotBeDecidedAndFreesItsDates() throws Exception {
        long id = create(ALICE, annual("2030-06-10", "2030-06-11"));
        mvc.perform(post("/api/leave-requests/" + id + "/cancel").with(ALICE).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(post("/api/leave-requests/" + id + "/approve").with(MARIA).with(csrf())).andExpect(status().isConflict());
        mvc.perform(json(post("/api/leave-requests").with(ALICE), annual("2030-06-10", "2030-06-11"))).andExpect(status().isCreated());
    }

    @Test
    void managerQueueShowsOnlyPendingOldestFirst() throws Exception {
        long first = create(ALICE, annual("2030-06-10", "2030-06-10"));
        long second = create(BOB, annual("2030-06-11", "2030-06-11"));
        mvc.perform(get("/api/leave-requests").param("status", "PENDING").with(MARIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].status", everyItem(is("PENDING"))))
                .andExpect(jsonPath("$[-2].id").value((int) first))
                .andExpect(jsonPath("$[-1].id").value((int) second));
    }

    @Test
    void unknownRequestGets404() throws Exception {
        mvc.perform(post("/api/leave-requests/999999/approve").with(MARIA).with(csrf())).andExpect(status().isNotFound());
    }

    // ---------- helpers ----------

    private long create(RequestPostProcessor who, String body) throws Exception {
        String response = mvc.perform(json(post("/api/leave-requests").with(who), body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String annual(String start, String end) {
        return body("ANNUAL", start, end);
    }

    private static String body(String type, String start, String end) {
        return "{\"leaveType\":\"" + type + "\",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
    }
}
