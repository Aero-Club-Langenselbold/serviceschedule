package de.ct.manager.schedule.tenant;

/**
 * {@code current_setting} of PostgreSQL for the tests on H2 (db/vendor/h2): rows
 * inserted without naming a club get the one of the running code, else the one of the tests.
 */
public final class H2CurrentSetting {

    private H2CurrentSetting() {
    }

    public static String currentSetting(String name) {
        if (!CurrentTenant.SESSION_VARIABLE.equals(name)) {
            throw new IllegalArgumentException("unrecognized configuration parameter " + name);
        }
        String club = TenantContext.current();
        return club == null ? TestTenant.ID : club;
    }
}
