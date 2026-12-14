package de.ct.manager.schedule.security;

import java.io.IOException;
import java.util.List;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.NoMembershipException;
import de.ct.manager.schedule.user.User;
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
 * On the way in ({@code /auth/**}) a session does not count: the club is the one the request names
 * ({@link #CLUB_PARAMETER}), else the only one there is ({@link Tenants#onlyActive()}). A parameter and no field of the
 * body, because the club has to be known before the Hibernate session opens. The own clubs of an account
 * ({@code /auth/tenants}, {@code /auth/switch-tenant}) need a session like everything else.
 */
@Slf4j
public class AuthTokenFilter extends OncePerRequestFilter {

    /** Tells the user interface that the session is of no use any more, unlike a missing right. */
    static final String NO_ACCESS_CODE = "TENANT_ACCESS";

    /** The id of the club to sign in to. */
    public static final String CLUB_PARAMETER = "tenant";

    private static final List<String> SIGN_IN_PATHS = List.of("/auth/", "/public/");
    private static final List<String> SESSION_PATHS = List.of("/auth/tenants", "/auth/switch-tenant/");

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
        String path = request.getServletPath();
        if (SIGN_IN_PATHS.stream().anyMatch(path::startsWith) && SESSION_PATHS.stream().noneMatch(path::startsWith)) {
            try (var club = TenantContext.enter(signInClub(request))) {
                filterChain.doFilter(request, response);
            }
            return;
        }
        Session session = null;
        try {
            session = sessionOf(parseJwt(request));
        } catch (NoMembershipException e) {
            log.info("Session refused: {}", e.getMessage());
            refuse(response);
            return;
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
        } else {
            // the alarm system signs in with its passphrase, AlarmPassphraseFilter has set its club
            filterChain.doFilter(request, response);
        }
    }

    /** A club that does not exist (any more) is none, nobody gets into it. */
    private String signInClub(HttpServletRequest request) {
        String wanted = request.getParameter(CLUB_PARAMETER);
        if (StringUtils.hasText(wanted)) {
            return tenants.isActive(wanted) ? wanted : null;
        }
        return tenants.onlyActive().orElse(null);
    }

    /**
     * The session of a valid token, null without one. Tokens from before the clubs do not count, their users sign in
     * again. {@link NoMembershipException} if the membership ended or the club is not active; super administrators then
     * still have the platform, but not through the kiosk, somebody working as them or the Vereinsflieger of a club that
     * shares the installation ({@link MembershipService#details(User, LoginMethod)}).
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
        boolean withoutPlatform = kiosk || impersonated || isOfOneClub(jwtUtils.getLoginMethod(jwt));
        if (user.isPlatformOnly()) {
            if (withoutPlatform) {
                throw new NoMembershipException(user.getUsername());
            }
            return new Session(user, null);
        }
        if (kiosk) {
            // kiosk sessions keep only the rights of a plain member, whatever the user holds
            user = UserDetailsImpl.kiosk(user);
        } else if (withoutPlatform) {
            // working as another user never carries the platform role, even if the user got it meanwhile
            user = UserDetailsImpl.withoutSuperAdmin(user);
        }
        return new Session(user, tenantId);
    }

    /** Like {@link MembershipService#isPlatformWithheld(LoginMethod)}. */
    private boolean isOfOneClub(LoginMethod loginMethod) {
        return loginMethod == LoginMethod.CLUB || (loginMethod == LoginMethod.VF && tenants.isShared());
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
