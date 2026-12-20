package com.geeree.leave.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

/**
 * Authentication approach (README decision log):
 * - Email and password, checked against a BCrypt hash in the database.
 * - On success the server creates a session; the browser only holds an HttpOnly session
 *   cookie, which JavaScript cannot read. No tokens are stored in the browser.
 * - CSRF protection stays on, using Spring's setup for single-page apps: the token is in a
 *   readable XSRF-TOKEN cookie and must be echoed in the X-XSRF-TOKEN header on every change.
 * - API errors are status codes, not redirects: 401 when signed out, 403 when not allowed.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/health").permitAll()
                // Spring Boot's error page. Without this, a 403 (e.g. missing CSRF token)
                // was re-checked as a signed-out request and came back as 401 (defect D2).
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers("/api/auth/login").permitAll()
                .anyRequest().authenticated())

            // Login: POST /api/auth/login with form fields email and password.
            // Spring handles the password check, a new session id (against session fixation)
            // and a fresh CSRF token.
            .formLogin(form -> form
                .loginProcessingUrl("/api/auth/login")
                .usernameParameter("email")
                .passwordParameter("password")
                .successHandler((request, response, authentication) ->
                        response.setStatus(HttpStatus.NO_CONTENT.value()))
                .failureHandler((request, response, exception) ->
                        response.sendError(HttpStatus.UNAUTHORIZED.value(), "Wrong email or password")))

            // Logout: POST /api/auth/logout ends the session and deletes the cookie.
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))

            .csrf(csrf -> csrf.spa())

            // Signed-out API calls get 401 instead of a redirect to a login page.
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));

        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
