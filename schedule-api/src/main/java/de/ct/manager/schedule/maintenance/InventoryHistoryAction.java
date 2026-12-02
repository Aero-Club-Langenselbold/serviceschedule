package de.ct.manager.schedule.maintenance;

public enum InventoryHistoryAction {
    CREATED, UPDATED, COUNTED,
    /** Booked out of the stock by a logbook entry. */
    LOGBOOK_CONSUMED,
    /** Booked back into the stock because a logbook entry used less or was deleted. */
    LOGBOOK_RETURNED,
    /** Booked out of the stock as material of a task. */
    TASK_CONSUMED,
    /** Booked back into the stock because a task used less or the line (or the task) was deleted. */
    TASK_RETURNED,
    /** Booked out of the stock as material of a defect. */
    DEFECT_CONSUMED,
    /** Booked back into the stock because a defect used less or the line (or the defect) was deleted. */
    DEFECT_RETURNED;

    /** Booked out of the stock by a logbook entry, a task or a defect. */
    public boolean isBookedOut() {
        return this == LOGBOOK_CONSUMED || this == TASK_CONSUMED || this == DEFECT_CONSUMED;
    }

    /** Booked back into the stock by a logbook entry, a task or a defect (less was used, not a restock). */
    public boolean isBookedBack() {
        return this == LOGBOOK_RETURNED || this == TASK_RETURNED || this == DEFECT_RETURNED;
    }
}
