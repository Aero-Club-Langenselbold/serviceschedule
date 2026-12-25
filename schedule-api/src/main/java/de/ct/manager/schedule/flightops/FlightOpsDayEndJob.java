package de.ct.manager.schedule.flightops;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.tenant.Tenants;

/**
 * Ends the flight operations still running when the day is over, withdrawing every release, in every club
 * ({@code schedule.flight-ops-day-end.cron}: default 00:05, {@code -} switches the job off). The first access of the
 * next day does the same, so a missed run changes nothing.
 */
@Component
public class FlightOpsDayEndJob {

    private final FlightOpsService service;
    private final Tenants tenants;

    public FlightOpsDayEndJob(FlightOpsService service, Tenants tenants) {
        this.service = service;
        this.tenants = tenants;
    }

    @Scheduled(cron = "${schedule.flight-ops-day-end.cron:0 5 0 * * *}", zone = "${schedule.calendar.timezone:Europe/Berlin}")
    public void endOverdueDays() {
        tenants.forEachActive("The end of the flight operations", () -> service.endOverdueDays());
    }
}
