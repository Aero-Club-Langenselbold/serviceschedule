package de.ct.manager.schedule.event;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import jakarta.servlet.http.HttpServletRequest;

/** Taking part, voting (§ 38 BGB) and answering an invitation is personal: nobody does it working as somebody else or as the club. */
@Component
class OwnSession {

    private final JwtUtils jwtUtils;

    OwnSession(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    void require(HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        if (jwtUtils.getImpersonatorFromJwtToken(token) != null || jwtUtils.getClubWork(token) != null) {
            throw new AccessDeniedException("Not while working as another user");
        }
    }
}
