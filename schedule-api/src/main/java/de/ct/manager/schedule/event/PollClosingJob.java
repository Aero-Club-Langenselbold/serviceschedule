package de.ct.manager.schedule.event;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.tenant.Tenants;

/**
 * Closes the polls whose time is up, also in clubs that switched the module off meanwhile. Late votes are refused before
 * already. {@code schedule.event-polls.cron}: default every 5 seconds, {@code -} switches the job off.
 */
@Component
public class PollClosingJob {

    private final PollService polls;
    private final Tenants tenants;

    public PollClosingJob(PollService polls, Tenants tenants) {
        this.polls = polls;
        this.tenants = tenants;
    }

    @Scheduled(cron = "${schedule.event-polls.cron:*/5 * * * * *}")
    public void closeDuePolls() {
        tenants.forEachActive("Closing polls", () -> polls.due().forEach(due -> polls.closeDue(due.eventId(), due.pollId())));
    }
}
