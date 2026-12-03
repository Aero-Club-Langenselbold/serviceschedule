package de.ct.manager.schedule.achievement;

import java.util.List;

/**
 * The catalog of all achievements, in the order of the trophy overview. To add one: define it here, add it to
 * {@link #ALL}, add its icon to the client bundle ({@code schedule-ui/achievement-icons.ts}), add its name and
 * description to the table {@code achievement_text} with a Flyway migration (English is required, it is the fallback of
 * every other language) and call {@link AchievementService#award} where the user earns it. Never rename a key, users
 * would lose the trophy.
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

    private static AchievementDefinition of(String key, AchievementCategory category, String icon) {
        return new AchievementDefinition(key, category, ICONS + icon);
    }

    public static final List<AchievementDefinition> ALL = List.of(
            of(AVAILABILITIES_SAVED, AchievementCategory.SCHEDULE, "saluting-face"),
            of(REQUEST_REPORTED, AchievementCategory.GENERAL, "star"),
            of(DEFECT_REPORTED, AchievementCategory.MAINTENANCE, "broken-heart"),
            of(DEFECT_STARTED, AchievementCategory.MAINTENANCE, "screwdriver"),
            of(DEFECT_DONE, AchievementCategory.MAINTENANCE, "index-pointing-at-the-viewer"),
            of(DEFECT_REOPENED, AchievementCategory.MAINTENANCE, "crying-face"),
            of(TASK_STARTED, AchievementCategory.MAINTENANCE, "pick"),
            of(BEGINNER_TASK_DONE, AchievementCategory.MAINTENANCE, "baby"),
            of(ADVANCED_TASK_DONE, AchievementCategory.MAINTENANCE, "person-superhero"),
            of(LOGBOOK_ENTRY_WRITTEN, AchievementCategory.MAINTENANCE, "flying-saucer"),
            of(INVENTORY_USED, AchievementCategory.MAINTENANCE, "money-with-wings"),
            of(CHECKLIST_SUBMITTED, AchievementCategory.OPERATIONS, "smiling-face-with-sunglasses"),
            of(ICS_DOWNLOADED, AchievementCategory.SCHEDULE, "alarm-clock"),
            of(KIOSK_PIN_SET, AchievementCategory.GENERAL, "red-question-mark"),
            of(KIOSK_SIGNED_IN, AchievementCategory.GENERAL, "rainbow"),
            of(WINCH_LAUNCH_COUNTED, AchievementCategory.OPERATIONS, "knot"),
            of(PHOTO_UPLOADED, AchievementCategory.GENERAL, "camera-with-flash"),
            of(WINCH_INCIDENT_REPORTED, AchievementCategory.OPERATIONS, "scissors"),
            of(WINCH_TEN_INCIDENTS_A_DAY, AchievementCategory.OPERATIONS, "collision"),
            of(TASK_CREATED, AchievementCategory.MAINTENANCE, "delivery-truck"),
            of(CHECKLIST_APPROVED, AchievementCategory.OPERATIONS, "clipboard"));
}
