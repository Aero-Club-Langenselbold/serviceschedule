package de.ct.manager.schedule.tenant;

import java.util.List;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

/** Runs every {@link TenantStartTask} for every active club after the start. */
@Component
public class TenantStartTasks {

    private final Tenants tenants;
    private final List<TenantStartTask> tasks;

    public TenantStartTasks(Tenants tenants, List<TenantStartTask> tasks) {
        this.tenants = tenants;
        this.tasks = tasks;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void run() {
        tasks.forEach(task -> tenants.forEachActive("The start task of " + ClassUtils.getUserClass(task).getSimpleName(), task::atStart));
    }
}
