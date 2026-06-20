package com.mqf.personalplanning.auth;

import java.util.UUID;

public record CurrentUser(UUID id, String username, UserRole role) {

    public static CurrentUser fromPrincipal(UserPrincipal principal) {
        return new CurrentUser(principal.id(), principal.getUsername(), principal.role());
    }
}
