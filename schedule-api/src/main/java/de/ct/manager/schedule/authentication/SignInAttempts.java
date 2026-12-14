package de.ct.manager.schedule.authentication;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.tenant.TenantContext;
import lombok.extern.slf4j.Slf4j;

/**
 * Failed attempts of a sign in by key (account, address), in memory: after too many failures the key is locked for a
 * while ({@code 429}). Unknown accounts are counted like known ones, so the lock tells nothing about them.
 */
@Slf4j
public class SignInAttempts {

    /** Failures count for a day; keys come from the request, so old ones are dropped instead of kept for good. */
    private static final Duration FORGET_AFTER = Duration.ofDays(1);
    private static final int PRUNE_ABOVE = 1000;

    private record Attempts(int failures, Instant lockedUntil, Instant lastFailure) {
    }

    private final String name;
    private final int maxFailures;
    private final Duration lockDuration;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public SignInAttempts(String name, int maxFailures, Duration lockDuration) {
        this.name = name;
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
    }

    /**
     * The key of an account in the club of the request: a lock in one club must not tell (nor hinder) anybody in another
     * one.
     */
    public static String key(String username) {
        return TenantContext.current() + ":" + username.toLowerCase(Locale.ROOT);
    }

    public void requireUnlocked(String key, Clock clock) {
        Attempts previous = attempts.get(key);
        if (previous != null && previous.lockedUntil() != null && previous.lockedUntil().isAfter(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts");
        }
    }

    public void recordFailure(String key, Clock clock) {
        Instant now = clock.instant();
        if (attempts.size() > PRUNE_ABOVE) {
            attempts.values().removeIf(entry -> isForgotten(entry, now));
        }
        attempts.compute(key, (k, current) -> {
            int failures = current == null || isForgotten(current, now) || (current.lockedUntil() != null && !current.lockedUntil().isAfter(now))
                    ? 1 : current.failures() + 1;
            if (failures >= maxFailures) {
                log.warn("{} for {} locked after {} failed attempts", name, k, failures);
                return new Attempts(0, now.plus(lockDuration), now);
            }
            return new Attempts(failures, null, now);
        });
    }

    private static boolean isForgotten(Attempts entry, Instant now) {
        return entry.lastFailure().plus(FORGET_AFTER).isBefore(now);
    }

    public void clear(String key) {
        attempts.remove(key);
    }

    public void clearAll() {
        attempts.clear();
    }
}
