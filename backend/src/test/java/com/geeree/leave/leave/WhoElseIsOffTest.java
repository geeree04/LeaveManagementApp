package com.geeree.leave.leave;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Task #9: when reviewing, the manager sees who else is off on overlapping dates.
 * Uses dates in 2042 so the seeded requests don't interfere. Each test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class WhoElseIsOffTest {

    static final RequestPostProcessor ALICE = user("alice.employee@example.test").roles("EMPLOYEE");
    static final RequestPostProcessor BOB = user("bob.employee@example.test").roles("EMPLOYEE");
    static final RequestPostProcessor MARIA = user("maria.manager@example.test").roles("MANAGER");

    @Autowired MockMvc mvc;

    @Test
    void managerSeesOtherPeopleOffOnOverlappingDates() throws Exception {
        long alice = create(ALICE, "2042-03-03", "2042-03-07");   // Mon-Fri
        create(BOB, "2042-03-06", "2042-03-10");                  // Thu-Mon, overlaps Thu-Fri

        mvc.perform(get("/api/leave-requests").param("status", "PENDING").with(MARIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + alice + ")].alsoOff[*].fullName", contains("Bob Test (employee)")))
                .andExpect(jsonPath("$[?(@.id == " + alice + ")].alsoOff[*].startDate", contains("2042-03-06")))
                .andExpect(jsonPath("$[?(@.id == " + alice + ")].alsoOff[*].status", contains("PENDING")));
    }

    @Test
    void ownRequestsAndNonOverlappingDatesAreNotListed() throws Exception {
        long alice = create(ALICE, "2042-04-07", "2042-04-08");
        create(ALICE, "2042-04-09", "2042-04-09");               // her own other request
        create(BOB, "2042-04-10", "2042-04-11");                 // after hers, no overlap

        mvc.perform(get("/api/leave-requests").param("status", "PENDING").with(MARIA))
                .andExpect(jsonPath("$[?(@.id == " + alice + ")].alsoOff[*]", empty()));
    }

    @Test
    void cancelledAndRejectedRequestsDoNotCountAsOff() throws Exception {
        long alice = create(ALICE, "2042-05-05", "2042-05-09");
        long bobCancelled = create(BOB, "2042-05-05", "2042-05-05");
        long bobRejected = create(BOB, "2042-05-06", "2042-05-06");
        mvc.perform(post("/api/leave-requests/" + bobCancelled + "/cancel").with(BOB).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/leave-requests/" + bobRejected + "/reject").with(MARIA).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"No\"}")).andExpect(status().isOk());

        mvc.perform(get("/api/leave-requests").param("status", "PENDING").with(MARIA))
                .andExpect(jsonPath("$[?(@.id == " + alice + ")].alsoOff[*]", empty()));
    }

    @Test
    void employeesNeverSeeWhoElseIsOff() throws Exception {
        create(ALICE, "2042-06-02", "2042-06-03");
        create(BOB, "2042-06-02", "2042-06-03");
        mvc.perform(get("/api/leave-requests/mine").with(ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].alsoOff").doesNotExist());
    }

    private long create(RequestPostProcessor who, String start, String end) throws Exception {
        String body = "{\"leaveType\":\"ANNUAL\",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
        String response = mvc.perform(post("/api/leave-requests").with(who).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }
}
