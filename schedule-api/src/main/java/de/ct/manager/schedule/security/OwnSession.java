package de.ct.manager.schedule.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * What is personal, nobody does or sees working as somebody else or as the club: voting (§ 38 BGB), taking part, answering an
 * invitation, the own routes of the flight preparation.
 */
@Component
public class OwnSession {

    private final JwtUtils jwtUtils;

    OwnSession(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    public void require(HttpServletRequest http) {
        if (!is(http)) {
            throw new AccessDeniedException("Not while working as another user");
        }
    }

    /** Somebody working as the club is no member of it: what belongs to an account would change their own one. */
    public void requireMember(HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        if (jwtUtils.getImpersonatorFromJwtToken(token) == null && jwtUtils.getClubWork(token) != null) {
            throw new AccessDeniedException("Not while working as the club");
        }
    }

    public boolean is(HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        return jwtUtils.getImpersonatorFromJwtToken(token) == null && jwtUtils.getClubWork(token) == null;
    }
}
