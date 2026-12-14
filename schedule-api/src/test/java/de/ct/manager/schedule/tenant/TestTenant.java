package de.ct.manager.schedule.tenant;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * The club the tests work in: the one of the migration V4.0. Registered for every test (META-INF/services), so the thread
 * of the test and the tokens it creates belong to it; requests over HTTP run in other threads and get their club from the token.
 */
public class TestTenant implements BeforeAllCallback, BeforeEachCallback, AfterAllCallback {

    public static final String ID = "7e0a0000-0000-4000-8000-000000000001";

    @Override
    public void beforeAll(ExtensionContext context) {
        TenantContext.enter(ID);
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        TenantContext.enter(ID);
    }

    @Override
    public void afterAll(ExtensionContext context) {
        TenantContext.enter(null);
    }
}
