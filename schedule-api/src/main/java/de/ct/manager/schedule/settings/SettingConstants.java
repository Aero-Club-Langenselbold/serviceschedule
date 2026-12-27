package de.ct.manager.schedule.settings;

import java.util.List;

public final class SettingConstants {
    public static final String MIN_PARTICIPATION_COUNT = "min_participation_count";
    /** Range of services per plan a member gets for a newly given service (import, new member, service added): minimum. */
    public static final String DEFAULT_MIN_ASSIGNMENTS = "default_min_assignments";
    /** … and maximum (empty = no limit). */
    public static final String DEFAULT_MAX_ASSIGNMENTS = "default_max_assignments";
    public static final String SECURITY_QUESTION = "security_feature_question";
    public static final String SECURITY_ANSWER = "security_feature_answer";
    public static final String ALARM_PASSWORD = "alarm_password";
    /** The Vereinsflieger API key, encrypted (see {@code VFApiKeyStore}); it has its own endpoint and never leaves the backend. */
    public static final String VF_API_KEY = "vf_api_key";
    /** The API key of the WhatsApp gateway, encrypted, and its address, and the one of the application for the links in the messages (see {@code WhatsAppSettings}). */
    public static final String WHATSAPP_API_KEY = "whatsapp_api_key";
    public static final String WHATSAPP_URL = "whatsapp_url";
    public static final String WHATSAPP_APP_URL = "whatsapp_app_url";

    /**
     * Common settings of the service plans, maintained by schedule administrators in their own tab of the settings
     * (with country and state); every other common setting is for administrators only.
     */
    public static final List<String> SCHEDULE_KEYS = List.of(MIN_PARTICIPATION_COUNT, DEFAULT_MIN_ASSIGNMENTS, DEFAULT_MAX_ASSIGNMENTS);

    /**
     * Common settings with their own endpoints (the Vereinsflieger sign in: API key, security question and answer, see
     * {@code VFApiKeyController}; the WhatsApp gateway, see {@code WhatsAppController}): never listed or saved with the other common settings. The login page gets the
     * security question from {@code GET /auth/login-options}.
     */
    public static final List<String> INTERNAL_KEYS = List.of(VF_API_KEY, SECURITY_QUESTION, SECURITY_ANSWER, WHATSAPP_API_KEY, WHATSAPP_URL,
            WHATSAPP_APP_URL);

    private SettingConstants() {
    }
}
