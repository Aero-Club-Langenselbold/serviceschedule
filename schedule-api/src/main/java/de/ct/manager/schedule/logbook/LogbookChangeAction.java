package de.ct.manager.schedule.logbook;

/**
 * What happened to a record of the equipment, for logbook entries of the kind {@link LogbookKind#CHANGE}. The UI
 * translates it ({@code maintenance.logbook.changes.actions.*}); the subject of the entry is its summary (the title, for
 * checklists the {@code ChecklistKind}).
 */
public enum LogbookChangeAction {
    /** The checklist (template) of the start or the end of operations was changed. */
    CHECKLIST_CHANGED,
    /** The checklist (template) of the start or the end of operations was deleted. */
    CHECKLIST_DELETED,
    /** The checklist of today still in progress was discarded, because its template was deleted and created anew. */
    CHECKLIST_DISCARDED,
    DEFECT_DELETED,
    TASK_DELETED;

    /** Whether the subject (summary) is a {@code ChecklistKind}. */
    public boolean isChecklist() {
        return name().startsWith("CHECKLIST_");
    }
}
