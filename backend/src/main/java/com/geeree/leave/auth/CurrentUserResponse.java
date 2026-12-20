package com.geeree.leave.auth;

import com.geeree.leave.user.AppUser;
import com.geeree.leave.user.Role;

/** What the frontend learns about the signed-in user. Never includes the password hash. */
public record CurrentUserResponse(Long id, String email, String fullName, Role role) {

    static CurrentUserResponse from(AppUser user) {
        return new CurrentUserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }
}
