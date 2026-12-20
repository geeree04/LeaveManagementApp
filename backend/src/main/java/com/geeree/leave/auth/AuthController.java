package com.geeree.leave.auth;

import com.geeree.leave.user.AppUserRepository;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Login and logout themselves are handled by Spring Security (see SecurityConfig).
 * This controller only answers "who am I?" and hands out the CSRF token.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AppUserRepository users;

    public AuthController(AppUserRepository users) {
        this.users = users;
    }

    /** 200 with the user if signed in; Spring Security returns 401 before this runs if not. */
    @GetMapping("/me")
    public CurrentUserResponse me(Principal principal) {
        return users.findByEmailIgnoreCase(principal.getName())
                .map(CurrentUserResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /**
     * Loads the CSRF token so its cookie (XSRF-TOKEN) is set. The frontend calls this
     * on start and after login or logout, then sends the value back in the X-XSRF-TOKEN header.
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }
}
