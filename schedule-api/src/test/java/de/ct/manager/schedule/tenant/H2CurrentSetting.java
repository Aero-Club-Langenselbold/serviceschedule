package de.ct.manager.schedule.tenant;

/** {@code current_setting} of PostgreSQL for the tests on H2 (db/vendor/h2): rows inserted without a club get the one of the tests. */
public final class H2CurrentSetting {

    private H2CurrentSetting() {
    }

    public static String currentSetting(String name) {
        if (!CurrentTenant.SESSION_VARIABLE.equals(name)) {
            throw new IllegalArgumentException("unrecognized configuration parameter " + name);
        }
        return CurrentTenant.LANGENSELBOLD;
    }
}
