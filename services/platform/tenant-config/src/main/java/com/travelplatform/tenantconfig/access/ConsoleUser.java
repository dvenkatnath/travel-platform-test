package com.travelplatform.tenantconfig.access;

import java.time.Instant;
import java.util.Set;

/** A bank staff member's console access. Identity is the bank's; rights are set here. */
public record ConsoleUser(String id, String name, String email, String title, Set<ConsoleRole> roles,
                          UserStatus status, Instant createdAt, Instant lastSignInAt) {

    public ConsoleUser {
        roles = Set.copyOf(roles);
    }

    public boolean canManageUsers() {
        return status != UserStatus.DISABLED && roles.contains(ConsoleRole.USERS);
    }

    public ConsoleUser with(Set<ConsoleRole> newRoles, UserStatus newStatus, String newTitle) {
        return new ConsoleUser(id, name, email, newTitle, newRoles, newStatus, createdAt, lastSignInAt);
    }
}
