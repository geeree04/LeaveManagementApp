package com.geeree.leave.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import com.geeree.leave.leave.LeaveRequestRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Security pass: SQL injection, script injection, mass assignment, and error-message leaks.
 * Session fixation is checked against the real server in qa/security-check.sh, because
 * MockMvc's mock session does not show the id change. Each test is rolled back afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class SecurityIntegrationTest {

    static final RequestPostProcessor ALICE = user("alice.employee@example.test").roles("EMPLOYEE");
    static final RequestPostProcessor MARIA = user("maria.manager@example.test").roles("MANAGER");

    /** Typical SQL injection and script payloads. */
    static final String[] PAYLOADS = {
        "'; DROP TABLE leave_request; --",
        "' OR '1'='1",
        "1; UPDATE app_user SET role='MANAGER' --",
        "<script>alert('x')</script>",
        "<img src=x onerror=alert(1)>",
        "\" } , \"status\": \"APPROVED",
    };

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LeaveRequestRepository requests;

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "alice.employee@example.test' --", "' OR 1=1; --", "admin'/*"})
    void sqlInjectionInTheLoginEmailIsRefused(String email) throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).param("email", email).param("password", "' OR '1'='1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void injectionTextInNotesAndCommentsIsStoredAsPlainTextAndChangesNothing() throws Exception {
        long before = requests.count();
        LocalDate monday = LocalDate.of(2040, 12, 3);
        for (int i = 0; i < PAYLOADS.length; i++) {
            String payload = PAYLOADS[i];
            String date = monday.plusWeeks(i).toString();
            String body = "{\"leaveType\":\"ANNUAL\",\"startDate\":\"" + date + "\",\"endDate\":\"" + date
                    + "\",\"note\":" + json(payload) + "}";
            String response = mvc.perform(post("/api/leave-requests").with(ALICE).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            assertThat((String) JsonPath.read(response, "$.note")).isEqualTo(payload);
            long id = ((Number) JsonPath.read(response, "$.id")).longValue();

            mvc.perform(post("/api/leave-requests/" + id + "/reject").with(MARIA).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":" + json(payload) + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.decisionComment").value(payload));
        }
        // Tables are intact, nothing else changed, and nobody became a manager.
        assertThat(requests.count()).isEqualTo(before + PAYLOADS.length);
        assertThat(jdbc.queryForObject("select count(*) from app_user where role = 'MANAGER'", Integer.class)).isEqualTo(1);
    }

    @Test
    void injectionTextInUrlValuesIsRefusedWithoutDetails() throws Exception {
        mvc.perform(get("/api/leave-requests").param("status", "PENDING' OR '1'='1").with(MARIA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The value of 'status' is not valid."))
                .andExpect(content().string(not(containsString("Exception"))))
                .andExpect(content().string(not(containsString("trace"))));
        mvc.perform(post("/api/leave-requests/{id}/approve", "1 OR 1=1").with(MARIA).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The value of 'id' is not valid."));
    }

    @Test
    void extraFieldsCannotSetStatusOwnerOrDecision() throws Exception {
        String body = """
                {"leaveType":"ANNUAL","startDate":"2040-11-05","endDate":"2040-11-05",
                 "status":"APPROVED","employee":{"id":2},"employeeId":2,"decidedBy":{"id":3},
                 "decisionComment":"self-approved","id":1,"version":99}""";
        mvc.perform(post("/api/leave-requests").with(ALICE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.employee.email").value("alice.employee@example.test"))
                .andExpect(jsonPath("$.decidedBy").isEmpty())
                .andExpect(jsonPath("$.decisionComment").isEmpty());
    }

    @Test
    void responsesNeverContainPasswordHashes() throws Exception {
        mvc.perform(get("/api/leave-requests").with(MARIA))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    private static String json(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
