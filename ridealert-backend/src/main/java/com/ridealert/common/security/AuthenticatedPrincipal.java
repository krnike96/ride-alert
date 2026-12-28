package com.ridealert.common.security;

import com.ridealert.auth.domain.Role;

import java.util.UUID;

public record AuthenticatedPrincipal(
        UUID subjectId,
        UUID companyId,
        Role role,
        String usernameOrCode
) {
}
