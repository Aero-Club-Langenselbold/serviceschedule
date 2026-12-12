package de.ct.manager.schedule.util;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The clock of the club: the only place that knows its time zone ({@code schedule.calendar.timezone}) and says which
 * day it is there, whatever the time zone of the server. Points in time ({@code Instant}) need no zone and are taken
 * with {@code Instant.now()}.
 */
@Component
public class ClubClock {

    private final Clock clock;

    @Autowired
    public ClubClock(@Value("${schedule.calendar.timezone:Europe/Berlin}") String zone) {
        this(Clock.system(ZoneId.of(zone)));
    }

    /** A clock that may stand still (tests); its zone is the one of the club. */
    public ClubClock(Clock clock) {
        this.clock = clock;
    }

    public ZoneId zone() {
        return clock.getZone();
    }

    /** The calendar day in the club. */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** The wall clock time in the club, to compare with local times such as those of the plans. */
    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
