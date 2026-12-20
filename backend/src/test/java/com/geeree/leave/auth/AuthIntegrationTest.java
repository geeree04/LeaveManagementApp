package com.geeree.leave.auth;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.geeree.leave.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Task #4: login, logout, 401 when signed out, CSRF required. Uses the seeded test users. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    MockMvc mvc;

    @Test
    void signedOutRequestsGet401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/leave-requests")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
    }

    @Test
    void loginWithCorrectPasswordStartsASession() throws Exception {
        MockHttpSession session = login("alice.employee@example.test", PASSWORD);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice.employee@example.test"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void emailIsNotCaseSensitive() throws Exception {
        MockHttpSession session = login("Maria.Manager@Example.test", PASSWORD);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }

    @Test
    void wrongPasswordAndUnknownEmailBothGet401() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf())
                        .param("email", "alice.employee@example.test").param("password", "wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf())
                        .param("email", "nobody@example.test").param("password", PASSWORD))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithoutCsrfTokenIsRefusedWith403() throws Exception {
        // Note: MockMvc does not forward errors to /error the way the real server does, so this
        // test cannot catch defect D2 (403 turning into 401). qa/auth-check.sh covers D2 against
        // the running stack; checked by removing the fix: this test still passed, the script failed.
        mvc.perform(post("/api/auth/login")
                        .param("email", "alice.employee@example.test").param("password", PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        MockHttpSession session = login("bob.employee@example.test", PASSWORD);

        mvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .param("email", email).param("password", password))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }
}
