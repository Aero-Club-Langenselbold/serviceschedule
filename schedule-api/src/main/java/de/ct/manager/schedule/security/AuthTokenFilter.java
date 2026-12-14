package de.ct.manager.schedule.security;

import java.io.IOException;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.NoMembershipException;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * Signs the request in with its token and sets the club of the session ({@link TenantContext}) for the rest of the
 * request. Roles and rights are read anew each time from the membership in this club.
 * <p>
 * Who is not signed in has a club only on the way in ({@code /auth/**}), see {@link Tenants#onlyActive()}.
 */
@Slf4j
public class AuthTokenFilter extends OncePerRequestFilter {

    /** Tells the user interface that the session is of no use any more, unlike a missing right. */
    static final String NO_ACCESS_CODE = "TENANT_ACCESS";

    private static final String SIGN_IN_PATHS = "/auth/";

    private final JwtUtils jwtUtils;
    private final UserDetailsService userDetailsService;
    private final Tenants tenants;

    public AuthTokenFilter(JwtUtils jwtUtils, UserDetailsService userDetailsService, Tenants tenants) {
        this.jwtUtils = jwtUtils;
        this.userDetailsService = userDetailsService;
        this.tenants = tenants;
    }

    /** A signed in user with the club their session works in, {@code null} for a session of the platform only. */
    private record Session(UserDetailsImpl user, String tenantId) {
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        boolean signIn = request.getServletPath().startsWith(SIGN_IN_PATHS);
        Session session = null;
        try {
            session = sessionOf(parseJwt(request));
        } catch (NoMembershipException e) {
            log.info("Session refused: {}", e.getMessage());
            if (!signIn) {
                refuse(response);
                return;
            }
        } catch (Exception e) {
            log.error("Cannot set user authentication: {}", e.getMessage());
        }

        if (session != null) {
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    session.user(), null, session.user().getAuthorities());
            authentication.setDetails(session.user());
            SecurityContextHolder.getContext().setAuthentication(authentication);
            try (var club = TenantContext.enter(session.tenantId())) {
                filterChain.doFilter(request, response);
            }
        } else if (signIn) {
            try (var club = TenantContext.enter(tenants.onlyActive().orElse(null))) {
                filterChain.doFilter(request, response);
            }
        } else {
            // the alarm system signs in with its passphrase, AlarmPassphraseFilter has set its club
            filterChain.doFilter(request, response);
        }
    }

    /**
     * The session of a valid token, null without one. Tokens from before the clubs do not count, their users sign in
     * again. {@link NoMembershipException} if the membership ended or the club is not active; super administrators then
     * still have the platform, but not through the kiosk or somebody working as them.
     */
    private Session sessionOf(String jwt) {
        if (jwt == null || !jwtUtils.validateJwtToken(jwt)) {
            return null;
        }
        String tenantId = jwtUtils.getTenantFromJwtToken(jwt);
        if (tenantId == null) {
            return null;
        }
        boolean kiosk = jwtUtils.isKioskToken(jwt);
        boolean impersonated = jwtUtils.getImpersonatorFromJwtToken(jwt) != null;
        UserDetailsImpl user;
        try (var club = TenantContext.enter(tenants.isActive(tenantId) ? tenantId : null)) {
            user = (UserDetailsImpl) userDetailsService.loadUserByUsername(jwtUtils.getUserNameFromJwtToken(jwt));
        }
        if (user.isPlatformOnly()) {
            if (kiosk || impersonated) {
                throw new NoMembershipException(user.getUsername());
            }
            return new Session(user, null);
        }
        if (kiosk) {
            // kiosk sessions keep only the rights of a plain member, whatever the user holds
            user = UserDetailsImpl.kiosk(user);
        } else if (impersonated) {
            // working as another user never carries the platform role, even if the user got it meanwhile
            user = UserDetailsImpl.withoutSuperAdmin(user);
        }
        return new Session(user, tenantId);
    }

    private static void refuse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"No access to the club\",\"code\":\"" + NO_ACCESS_CODE + "\"}");
    }

    public static String parseJwt(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");

        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }

        return null;
    }
}
