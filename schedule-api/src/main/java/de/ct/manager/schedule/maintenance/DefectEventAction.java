package de.ct.manager.schedule.maintenance;

/** Entries of the activity log of a defect; the UI translates them (maintenance.defect.actions.*). */
public enum DefectEventAction {
    REPORTED, UPDATED, COMMENTED, STARTED, DONE, REJECTED, REOPENED, ASSIGNED, UNASSIGNED, SIGNED, UNSIGNED,
    /** A logbook entry documents work on the defect (content: its summary) or no longer does. */
    LOGBOOK_LINKED, LOGBOOK_UNLINKED,
    /** Material of the inventory recorded on the defect (content: e.g. "3 l Motoröl"), its quantity changed, or removed. */
    MATERIAL_ADDED, MATERIAL_CHANGED, MATERIAL_REMOVED,
    /** A photo added or removed (content: its file name, if any). */
    PHOTO_ADDED, PHOTO_REMOVED,
    /** The location on the schema of the aircraft set, changed or removed (content: zone and view, e.g. WING_LEFT/BOTTOM, translated by the UI). */
    LOCATION_SET, LOCATION_CHANGED, LOCATION_REMOVED
}
