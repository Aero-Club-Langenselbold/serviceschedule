package de.ct.manager.schedule.security;

import java.security.Key;
import java.util.Date;
import java.util.Locale;
import java.util.stream.Stream;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.user.UserDetailsImpl;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

/** The tokens of the sessions. Each is for one club, the one it is created in ({@link TenantContext}). */
@Component
@Slf4j
public class JwtUtils {
    private static final String IMPERSONATOR_CLAIM = "impersonator";
    private static final String KIOSK_CLAIM = "kiosk";
    private static final String TENANT_CLAIM = "tenant";
    private static final String LOGIN_METHOD_CLAIM = "loginMethod";

    /**
     * How the user of a session signed in (claim {@code loginMethod}, lower case); kiosk sessions also have their own claim.
     * {@code CLUB}: with a password that only opens one club.
     */
    public enum LoginMethod { LOCAL, CLUB, VF, ADMIN, KIOSK }

    @Value("${app.jwtSecret}")
    private String jwtSecret;

    @Value("${app.jwtExpirationMs}")
    private int jwtExpirationMs;

    @Value("${app.jwtImpersonationExpirationMs:3600000}")
    private int jwtImpersonationExpirationMs;

    @Value("${app.jwtKioskExpirationMs:28800000}")
    private int jwtKioskExpirationMs;

    public String generateJwtToken(Authentication authentication) {
        return generateJwtToken((UserDetailsImpl) authentication.getPrincipal());
    }

    public String generateJwtToken(UserDetailsImpl userPrincipal) {
        return generateJwtToken(userPrincipal, null);
    }

    public String generateJwtToken(UserDetailsImpl userPrincipal, LoginMethod loginMethod) {
        return Jwts.builder()
                .subject(userPrincipal.getUsername())
                .claim(TENANT_CLAIM, tenantClaim())
                .claim(LOGIN_METHOD_CLAIM, claimOf(loginMethod))
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(getSecretKey())
                .compact();
    }

    public String generateImpersonationToken(UserDetailsImpl target, String impersonator) {
        return generateImpersonationToken(target, impersonator, null);
    }

    /** {@code loginMethod} is the one of the impersonator, whose session is restored from this token. */
    public String generateImpersonationToken(UserDetailsImpl target, String impersonator, LoginMethod loginMethod) {
        return Jwts.builder()
                .subject(target.getUsername())
                .claim(TENANT_CLAIM, tenantClaim())
                .claim(LOGIN_METHOD_CLAIM, claimOf(loginMethod))
                .claim(IMPERSONATOR_CLAIM, impersonator)
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtImpersonationExpirationMs))
                .signWith(getSecretKey())
                .compact();
    }

    // Kiosk sessions run on shared tablets, so they expire sooner than regular ones.
    public String generateKioskToken(UserDetailsImpl user) {
        return Jwts.builder()
                .subject(user.getUsername())
                .claim(TENANT_CLAIM, tenantClaim())
                .claim(KIOSK_CLAIM, true)
                .claim(LOGIN_METHOD_CLAIM, claimOf(LoginMethod.KIOSK))
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtKioskExpirationMs))
                .signWith(getSecretKey())
                .compact();
    }

    public boolean isKioskToken(String token) {
        return Boolean.TRUE.equals(parseClaims(token).get(KIOSK_CLAIM, Boolean.class));
    }

    private Key getSecretKey() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
    }

    /** Empty without a club (super administrators only), to tell these tokens from the ones of before the clubs. */
    private static String tenantClaim() {
        String tenantId = TenantContext.current();
        return tenantId == null ? "" : tenantId;
    }

    /** The club the session was opened for, empty for none; null for tokens from before the clubs. */
    public String getTenantFromJwtToken(String token) {
        return parseClaims(token).get(TENANT_CLAIM, String.class);
    }

    public String getUserNameFromJwtToken(String token) {
        return parseClaims(token).getSubject();
    }

    public String getImpersonatorFromJwtToken(String token) {
        return parseClaims(token).get(IMPERSONATOR_CLAIM, String.class);
    }

    /** How the session was opened; null for tokens without the claim (issued before it existed). */
    public LoginMethod getLoginMethod(String token) {
        String value = parseClaims(token).get(LOGIN_METHOD_CLAIM, String.class);
        return Stream.of(LoginMethod.values()).filter(method -> claimOf(method).equals(value)).findFirst().orElse(null);
    }

    private static String claimOf(LoginMethod method) {
        return method == null ? null : method.name().toLowerCase(Locale.ROOT);
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith((SecretKey) getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validateJwtToken(String authToken) {
        try {
            Jwts.parser()
                .verifyWith((SecretKey) getSecretKey())
                .build()
                .parse(authToken);
            return true;
        } catch (MalformedJwtException e) {
            log.error("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.error("JWT token is expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.error("JWT token is unsupported: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.error("JWT claims string is empty: {}", e.getMessage());
        }

        return false;
    }
}
