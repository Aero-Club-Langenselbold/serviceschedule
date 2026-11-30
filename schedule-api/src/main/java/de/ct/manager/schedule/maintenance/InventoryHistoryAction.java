package de.ct.manager.schedule.maintenance;

public enum InventoryHistoryAction {
    CREATED, UPDATED, COUNTED,
    /** Booked out of the stock by a logbook entry. */
    LOGBOOK_CONSUMED,
    /** Booked back into the stock because a logbook entry used less or was deleted. */
    LOGBOOK_RETURNED
}
