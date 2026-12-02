package de.ct.manager.schedule.settings;

import java.util.List;

public final class SettingConstants {
    public static final String MIN_PARTICIPATION_COUNT = "min_participation_count";
    public static final String SECURITY_QUESTION = "security_feature_question";
    public static final String SECURITY_ANSWER = "security_feature_answer";
    public static final String ALARM_PASSWORD = "alarm_password";

    /**
     * Common settings of the service plans, maintained by schedule administrators in their own tab of the settings
     * (with country and state); every other common setting is for administrators only.
     */
    public static final List<String> SCHEDULE_KEYS = List.of(MIN_PARTICIPATION_COUNT);

    /** Common settings anybody may read without signing in (the login page asks the security question). */
    public static final List<String> PUBLIC_KEYS = List.of(SECURITY_QUESTION);

    private SettingConstants() {
    }
}
