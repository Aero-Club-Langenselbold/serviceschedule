package de.ct.manager.schedule.tenant;

/** Something to bring up to date for every club when the application has started ({@link TenantStartTasks}). */
public interface TenantStartTask {

    /** Runs with the club set ({@link TenantContext}), in its own transaction if the method is transactional. */
    void atStart();
}
