package com.geeree.leave.leave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Performance: listing requests must not run one extra query per request (the "N+1" problem).
 * 60 requests from two employees, some decided by the manager, are listed; the number of SQL
 * statements must stay the same however many rows there are.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Transactional
@Import(TestcontainersConfiguration.class)
class QueryCountTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;
    Statistics stats;

    @BeforeEach
    void addManyRequests() {
        LocalDate monday = LocalDate.of(2041, 1, 7);
        for (int i = 0; i < 60; i++) {
            long employee = i % 2 == 0 ? 1 : 2;
            LocalDate day = monday.plusWeeks(i);
            boolean decided = i % 3 == 0;
            jdbc.update("""
                    insert into leave_request (employee_id, leave_type, start_date, end_date, status, decided_by, decided_at, created_at, updated_at, version)
                    values (?, 'ANNUAL', ?, ?, ?, ?, ?, now(), now(), 0)""",
                    employee, day, day, decided ? "APPROVED" : "PENDING",
                    decided ? 3L : null, decided ? java.sql.Timestamp.from(Instant.now()) : null);
        }
        stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
    }

    @Test
    void managerListUsesOneQueryWhateverTheNumberOfRows() throws Exception {
        mvc.perform(get("/api/leave-requests").with(user("maria.manager@example.test").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(60)));
        // one for the list, one for "who else is off" over the same dates (task #9), one spare
        assertThat(stats.getPrepareStatementCount()).as("SQL statements for the manager list").isLessThanOrEqualTo(3);
    }

    @Test
    void employeeListUsesOneQueryWhateverTheNumberOfRows() throws Exception {
        mvc.perform(get("/api/leave-requests/mine").with(user("alice.employee@example.test").roles("EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(30)));
        // one to find the signed-in user, one for the list
        assertThat(stats.getPrepareStatementCount()).as("SQL statements for my requests").isLessThanOrEqualTo(2);
    }
}
