package com.examguard.common.security;

import com.examguard.common.domain.Role;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ErrorCode;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {

    private CurrentUser() {
    }

    public static AppUserDetails require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof AppUserDetails details)) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return details;
    }

    public static UUID id() {
        return require().getId();
    }

    public static Role role() {
        return require().getRole();
    }

    public static boolean isAdmin() {
        return role() == Role.ADMIN;
    }

    public static boolean isProctor() {
        return role() == Role.PROCTOR;
    }

    public static boolean isCandidate() {
        return role() == Role.CANDIDATE;
    }
}
