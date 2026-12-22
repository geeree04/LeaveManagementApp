package com.geeree.leave.leave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import com.geeree.leave.user.AppUserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The employee's "My requests" order: leave that hasn't ended yet first (soonest at the top),
 * then past leave (most recent first). "Today" is passed in, so the test can place it in 2043
 * and use dates the API accepts. Rolled back after the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class MyRequestsOrderTest {

    @Autowired MockMvc mvc;
    @Autowired LeaveRequestRepository requests;
    @Autowired AppUserRepository users;

    @Test
    void upcomingSoonestFirstThenPastMostRecentFirst() throws Exception {
        long pastOlder = create("2043-01-05", "2043-01-06");
        long upcomingLater = create("2043-09-07", "2043-09-08");
        long pastRecent = create("2043-03-02", "2043-03-03");
        long ongoing = create("2043-05-25", "2043-06-05");     // started before "today", not ended
        long upcomingSoon = create("2043-06-15", "2043-06-16");

        LocalDate today = LocalDate.of(2043, 6, 1);
        Long alice = users.findByEmailIgnoreCase("alice.employee@example.test").orElseThrow().getId();
        List<Long> mine = requests.findMine(alice, today).stream()
                .map(LeaveRequest::getId)
                .filter(id -> List.of(pastOlder, upcomingLater, pastRecent, ongoing, upcomingSoon).contains(id))
                .toList();

        assertThat(mine).containsExactly(ongoing, upcomingSoon, upcomingLater, pastRecent, pastOlder);
    }

    private long create(String start, String end) throws Exception {
        String body = "{\"leaveType\":\"ANNUAL\",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
        String response = mvc.perform(post("/api/leave-requests")
                        .with(user("alice.employee@example.test").roles("EMPLOYEE")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }
}
