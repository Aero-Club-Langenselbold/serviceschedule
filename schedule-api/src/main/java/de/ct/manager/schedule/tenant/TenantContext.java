package de.ct.manager.schedule.tenant;

/**
 * The club the current thread works for. Set around everything that touches the data of a club: for a request by the
 * security filters (before the Hibernate session of the request opens, which keeps its club), for jobs and start tasks by
 * {@link Tenants#forEachActive}. Without one no data of any club is found ({@link CurrentTenant}).
 * <pre>
 * try (var club = TenantContext.enter(id)) { … }
 * </pre>
 */
public final class TenantContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    /** The id of the club, {@code null} without one. */
    public static String current() {
        return CURRENT.get();
    }

    /** Works for the club ({@code null}: for none) until the scope is closed, then for the one of before again. */
    public static Scope enter(String tenantId) {
        String previous = CURRENT.get();
        set(tenantId);
        return () -> set(previous);
    }

    private static void set(String tenantId) {
        if (tenantId == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(tenantId);
        }
    }

    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
