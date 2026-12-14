package de.ct.manager.schedule.platform;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.ct.manager.schedule.platform.PlatformAudit.Action;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.UserService;

import lombok.extern.slf4j.Slf4j;

/**
 * Deletes, once a day, the clubs whose grace period is over ({@link PlatformClubService#planDeletion}): every row of the
 * club, the accounts of those who belong to no other one and what the log of the platform tells about members. Entries of
 * the bug list stay. The time is set by {@code schedule.club-deletion.cron} (default 04:00), {@code -} switches the job off.
 */
@Component
@Slf4j
public class ClubDeletionJob {

    private final Tenants tenants;
    private final InClub inClub;
    private final UserService userService;
    private final PlatformAudit audit;
    private final TransactionTemplate transaction;

    public ClubDeletionJob(Tenants tenants, InClub inClub, UserService userService, PlatformAudit audit, PlatformTransactionManager transactionManager) {
        this.tenants = tenants;
        this.inClub = inClub;
        this.userService = userService;
        this.audit = audit;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(cron = "${schedule.club-deletion.cron:0 0 4 * * *}", zone = "${schedule.calendar.timezone:Europe/Berlin}")
    public void deleteDueClubs() {
        Instant now = Instant.now();
        for (String id : tenants.dueForDeletion(now)) {
            try {
                inClub.call(id, () -> transaction.execute(status -> {
                    delete(id, now);
                    return null;
                }));
                log.info("Deleted the club {} with all its data", id);
            } catch (RuntimeException e) {
                // nothing of it is gone, the next run tries again
                log.error("The deletion of the club {} failed", id, e);
            }
        }
    }

    private void delete(String id, Instant now) {
        int accounts = userService.anonymizeAccountsOnlyHere();
        audit.forgetMembersOf(id);
        audit.record(Action.CLUB_DELETED, audit.plannerOfDeletion(id), id, null);
        if (!tenants.delete(id, now)) {
            throw new IllegalStateException("The deletion was taken back meanwhile");
        }
        log.info("{} account(s) belonged to no other club than {} and were anonymised", accounts, id);
    }
}
