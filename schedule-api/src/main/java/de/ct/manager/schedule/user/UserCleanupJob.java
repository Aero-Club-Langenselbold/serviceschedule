package de.ct.manager.schedule.user;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Deletes, once a day, the users whose participant no longer exists (see {@link UserService#deleteUsersWithoutParticipant()}).
 * The time is set by {@code schedule.user-cleanup.cron} (default 03:30), {@code -} switches the job off.
 */
@Component
@Slf4j
public class UserCleanupJob {

    private final UserService userService;

    public UserCleanupJob(UserService userService) {
        this.userService = userService;
    }

    @Scheduled(cron = "${schedule.user-cleanup.cron:0 30 3 * * *}", zone = "${schedule.calendar.timezone:Europe/Berlin}")
    public void deleteUsersWithoutParticipant() {
        int deleted = userService.deleteUsersWithoutParticipant();
        log.info("User cleanup finished: {} user(s) without participant deleted", deleted);
    }
}
