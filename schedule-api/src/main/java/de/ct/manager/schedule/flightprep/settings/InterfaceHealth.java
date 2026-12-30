package de.ct.manager.schedule.flightprep.settings;

import java.time.Duration;
import java.time.Instant;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.TenantContext;
import lombok.extern.slf4j.Slf4j;

/** Notes for the settings how reading an interface went while members use it, in a session of its own. */
@Component
@Slf4j
public class InterfaceHealth {

    /** A success is not written for every request. */
    private static final Duration ENOUGH = Duration.ofMinutes(10);
    private static final Duration ENOUGH_FAILED = Duration.ofMinutes(1);

    private final InterfaceSettings settings;
    private final InClub inClub;

    public InterfaceHealth(InterfaceSettings settings, InClub inClub) {
        this.settings = settings;
        this.inClub = inClub;
    }

    /** {@code error} {@code null}: it answered. */
    public void record(InterfaceKind kind, InterfaceError error) {
        try {
            inClub.call(TenantContext.current(), () -> {
                FlightPrepInterface setting = settings.get(kind);
                if (error != null) {
                    if (setting.getLastError() != error || setting.getLastErrorAt().isBefore(Instant.now().minus(ENOUGH_FAILED))) {
                        settings.failed(kind, error);
                    }
                } else if (setting.getLastError() != null || setting.getLastSuccessAt() == null || setting.getLastSuccessAt().isBefore(Instant.now().minus(ENOUGH))) {
                    settings.succeeded(kind, false);
                }
                return null;
            });
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
            // somebody else noted the same at the same moment
            log.debug("Interface {} noted by another request", kind);
        }
    }
}
