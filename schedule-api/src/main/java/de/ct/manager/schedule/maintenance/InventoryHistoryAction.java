package de.ct.manager.schedule.maintenance;

public enum InventoryHistoryAction {
    CREATED, UPDATED,
    /** Counted in the list (no longer possible, kept for the history). */
    COUNTED,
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
    DEFECT_RETURNED,
    /** Booked out of the stock as material of an incident of the winch book. */
    WINCH_CONSUMED,
    /** Booked back into the stock because an incident of the winch book was deleted. */
    WINCH_RETURNED,
    /** Counted by a maintenance administrator in a stocktaking (also when the stock was right). */
    STOCKTAKEN,
    /** A goods receipt: the amount received (or the level raised). */
    RECEIVED;

    /** Booked out of the stock by a logbook entry, a task, a defect or the winch book. */
    public boolean isBookedOut() {
        return this == LOGBOOK_CONSUMED || this == TASK_CONSUMED || this == DEFECT_CONSUMED || this == WINCH_CONSUMED;
    }

    /** Booked back into the stock by a logbook entry, a task, a defect or the winch book (less was used, not a restock). */
    public boolean isBookedBack() {
        return this == LOGBOOK_RETURNED || this == TASK_RETURNED || this == DEFECT_RETURNED || this == WINCH_RETURNED;
    }
}
