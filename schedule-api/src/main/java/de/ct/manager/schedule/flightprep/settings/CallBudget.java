package de.ct.manager.schedule.flightprep.settings;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Keeps the requests to one interface below its limits: they count for the address of the server, so for all clubs of the
 * installation together. After a failure it pauses, so nobody waits for a server that does not answer. In memory, a restart
 * begins anew.
 */
public final class CallBudget {

    public record Limit(Duration period, double calls) {
    }

    private record Call(Instant at, double cost) {
    }

    private static final Duration PAUSE = Duration.ofMinutes(1);

    private final InstantSource clock;
    private final Limit[] limits;
    private final Duration longest;
    private final Deque<Call> calls = new ArrayDeque<>();
    private Instant pausedUntil = Instant.MIN;
    private InterfaceError reason;

    /** Without limits it only pauses. */
    public CallBudget(InstantSource clock, Limit... limits) {
        this.clock = clock;
        this.limits = limits.clone();
        this.longest = Arrays.stream(limits).map(Limit::period).max(Duration::compareTo).orElse(Duration.ZERO);
    }

    /**
     * Call it before every request. {@code share}: of the limits this kind of request may use up, so that what matters less
     * leaves something for the rest.
     */
    public synchronized void take(double cost, double share) throws InterfaceException {
        Instant now = clock.instant();
        if (now.isBefore(pausedUntil)) {
            throw new InterfaceException(reason);
        }
        while (!calls.isEmpty() && !calls.peekFirst().at().isAfter(now.minus(longest))) {
            calls.removeFirst();
        }
        for (Limit limit : limits) {
            Instant since = now.minus(limit.period());
            double used = calls.stream().filter(call -> call.at().isAfter(since)).mapToDouble(Call::cost).sum();
            if (used + cost > limit.calls() * share) {
                throw new InterfaceException(InterfaceError.RATE_LIMITED);
            }
        }
        if (limits.length > 0) {
            calls.addLast(new Call(now, cost));
        }
    }

    /** A refused request took less than announced. */
    public synchronized void giveBack(double cost) {
        if (limits.length > 0) {
            calls.addLast(new Call(clock.instant(), -cost));
        }
    }

    /** The interface did not answer as it should. An invalid answer may be about this one request only, so it does not pause. */
    public synchronized void failed(InterfaceError error) {
        if (error != InterfaceError.INVALID) {
            pausedUntil = clock.instant().plus(PAUSE);
            reason = error;
        }
    }
}
