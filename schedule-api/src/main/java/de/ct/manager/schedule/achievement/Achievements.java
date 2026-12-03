package de.ct.manager.schedule.achievement;

import java.util.List;

/**
 * The catalog of all achievements, in the order of the trophy overview. To add one: define it here, add it to
 * {@link #ALL}, add its icon to the client bundle in {@code schedule-ui/nuxt.config.ts} and call
 * {@link AchievementService#award} where the user earns it. Never rename a key, users would lose the trophy.
 */
public final class Achievements {

    private Achievements() {
    }

    // keys, used by the modules awarding them
    public static final String AVAILABILITIES_SAVED = "AVAILABILITIES_SAVED";
    public static final String REQUEST_REPORTED = "REQUEST_REPORTED";
    public static final String DEFECT_REPORTED = "DEFECT_REPORTED";
    public static final String DEFECT_STARTED = "DEFECT_STARTED";
    public static final String DEFECT_DONE = "DEFECT_DONE";
    public static final String DEFECT_REOPENED = "DEFECT_REOPENED";
    public static final String TASK_STARTED = "TASK_STARTED";
    public static final String BEGINNER_TASK_DONE = "BEGINNER_TASK_DONE";
    public static final String ADVANCED_TASK_DONE = "ADVANCED_TASK_DONE";
    public static final String LOGBOOK_ENTRY_WRITTEN = "LOGBOOK_ENTRY_WRITTEN";
    public static final String INVENTORY_USED = "INVENTORY_USED";
    public static final String CHECKLIST_SUBMITTED = "CHECKLIST_SUBMITTED";
    public static final String ICS_DOWNLOADED = "ICS_DOWNLOADED";
    public static final String KIOSK_PIN_SET = "KIOSK_PIN_SET";
    public static final String KIOSK_SIGNED_IN = "KIOSK_SIGNED_IN";
    public static final String WINCH_LAUNCH_COUNTED = "WINCH_LAUNCH_COUNTED";
    public static final String PHOTO_UPLOADED = "PHOTO_UPLOADED";
    public static final String WINCH_INCIDENT_REPORTED = "WINCH_INCIDENT_REPORTED";
    public static final String WINCH_TEN_INCIDENTS_A_DAY = "WINCH_TEN_INCIDENTS_A_DAY";
    public static final String TASK_CREATED = "TASK_CREATED";
    public static final String CHECKLIST_APPROVED = "CHECKLIST_APPROVED";

    /** Incidents one driver reports on one day for {@link #WINCH_TEN_INCIDENTS_A_DAY}. */
    public static final int INCIDENTS_A_DAY = 10;

    private static final String ICONS = "i-fluent-emoji-flat-";

    private static AchievementDefinition of(String key, AchievementCategory category, String icon, String nameDe, String nameEn,
            String descriptionDe, String descriptionEn) {
        return new AchievementDefinition(key, category, ICONS + icon, new LocalizedText(nameDe, nameEn), new LocalizedText(descriptionDe, descriptionEn));
    }

    public static final List<AchievementDefinition> ALL = List.of(
            of(AVAILABILITIES_SAVED, AchievementCategory.SCHEDULE, "saluting-face",
                    "Call of Duty", "Call of Duty",
                    "Speichere deine eigenen Verfügbarkeiten im Dienstplan.", "Save your own availabilities in the service plan."),
            of(REQUEST_REPORTED, AchievementCategory.GENERAL, "star",
                    "Hausmeister", "Caretaker",
                    "Melde einen Bug oder Verbesserungswunsch in der Applikation.", "Report a bug or a feature request in the application."),
            of(DEFECT_REPORTED, AchievementCategory.MAINTENANCE, "broken-heart",
                    "Hast du's kaputt gemacht?", "Did you break it?",
                    "Melde einen Mangel im Mängelbuch.", "Report a defect in the defect book."),
            of(DEFECT_STARTED, AchievementCategory.MAINTENANCE, "screwdriver",
                    "Sei ja vorsichtig", "Be careful now",
                    "Nimm einen Mangel in Bearbeitung.", "Start working on a defect."),
            of(DEFECT_DONE, AchievementCategory.MAINTENANCE, "index-pointing-at-the-viewer",
                    "Verein needs you", "The club needs you",
                    "Schließe einen Mangel als erledigt ab.", "Close a defect as done."),
            of(DEFECT_REOPENED, AchievementCategory.MAINTENANCE, "crying-face",
                    "War wohl doch nicht so einfach, was?", "Not that easy after all, huh?",
                    "Öffne einen geschlossenen Mangel wieder.", "Reopen a closed defect."),
            of(TASK_STARTED, AchievementCategory.MAINTENANCE, "pick",
                    "Da tut sich was", "Something's happening",
                    "Nimm deine erste Aufgabe in Bearbeitung.", "Start working on your first task."),
            of(BEGINNER_TASK_DONE, AchievementCategory.MAINTENANCE, "baby",
                    "Wir alle haben mal klein angefangen", "We all started small",
                    "Schließe eine Aufgabe für Einsteiger ab.", "Finish a task for beginners."),
            of(ADVANCED_TASK_DONE, AchievementCategory.MAINTENANCE, "person-superhero",
                    "Held der Arbeit", "Hero of labour",
                    "Schließe eine Aufgabe für Fortgeschrittene ab.", "Finish a task for experienced members."),
            of(LOGBOOK_ENTRY_WRITTEN, AchievementCategory.MAINTENANCE, "flying-saucer",
                    "Sternzeit 7209", "Stardate 7209",
                    "Trage etwas ins Logbuch ein.", "Write an entry into the logbook."),
            of(INVENTORY_USED, AchievementCategory.MAINTENANCE, "money-with-wings",
                    "Verschwender", "Big spender",
                    "Melde die Verwendung von Inventar.", "Report the use of inventory."),
            of(CHECKLIST_SUBMITTED, AchievementCategory.OPERATIONS, "smiling-face-with-sunglasses",
                    "Checkst Du?", "Check, mate?",
                    "Schließe eine Checkliste ab.", "Complete a checklist."),
            of(ICS_DOWNLOADED, AchievementCategory.SCHEDULE, "alarm-clock",
                    "So viele Dienste", "So many duties",
                    "Lade deine Dienste als ICS herunter.", "Download your services as ICS."),
            of(KIOSK_PIN_SET, AchievementCategory.GENERAL, "red-question-mark",
                    "Was mach ich denn damit?", "What am I supposed to do with this?",
                    "Vergib eine Kiosk-PIN.", "Set a kiosk PIN."),
            of(KIOSK_SIGNED_IN, AchievementCategory.GENERAL, "rainbow",
                    "Wonderland", "Wonderland",
                    "Melde dich im Kiosk-Modus an.", "Sign in in kiosk mode."),
            of(WINCH_LAUNCH_COUNTED, AchievementCategory.OPERATIONS, "knot",
                    "Und einer für Papa", "And one for daddy",
                    "Zähle einen Windenstart auf einem beliebigen Seil.", "Count a winch launch on any rope."),
            of(PHOTO_UPLOADED, AchievementCategory.GENERAL, "camera-with-flash",
                    "Fotograf", "Photographer",
                    "Lade ein Foto in einem beliebigen Bereich hoch.", "Upload a photo anywhere."),
            of(WINCH_INCIDENT_REPORTED, AchievementCategory.OPERATIONS, "scissors",
                    "Crash Kid", "Crash Kid",
                    "Melde einen Vorfall im Windenbuch.", "Report an incident in the winch book."),
            of(WINCH_TEN_INCIDENTS_A_DAY, AchievementCategory.OPERATIONS, "collision",
                    "Windenrammler", "Winch wrecker",
                    "Melde an einem Tag 10 Vorfälle auf der Winde.", "Report 10 winch incidents on one day."),
            of(TASK_CREATED, AchievementCategory.MAINTENANCE, "delivery-truck",
                    "Aufgabenbeschaffungsmensch", "Task procurement officer",
                    "Leg eine Aufgabe an.", "Create a task."),
            of(CHECKLIST_APPROVED, AchievementCategory.OPERATIONS, "clipboard",
                    "Besser als Papier, oder?", "Better than paper, right?",
                    "Nimm eine Checkliste ab.", "Approve a checklist."));
}
