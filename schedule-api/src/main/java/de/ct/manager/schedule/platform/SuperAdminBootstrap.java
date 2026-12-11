package de.ct.manager.schedule.platform;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.user.UserService;

/**
 * {@code app.bootstrapSuperAdmin=<e-mail>} makes that account the first super administrator of an installation that has
 * none (a new, empty one); as soon as there is one, the property has no effect any more.
 */
@Component
public class SuperAdminBootstrap {

    private final UserService userService;
    private final String username;

    public SuperAdminBootstrap(UserService userService, @Value("${app.bootstrapSuperAdmin:}") String username) {
        this.userService = userService;
        this.username = username;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void bootstrap() {
        userService.bootstrapSuperAdmin(username);
    }
}
