package de.ct.manager.schedule.tenant;

import java.util.function.Supplier;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManagerFactory;

/**
 * Works for another club than the one of the request. The Hibernate session of the request (and a running transaction)
 * belongs to its club for good, so both are set aside and everything inside gets its own. For what only becomes clear
 * within a request, e.g. which clubs an account belongs to; otherwise the club is set in the filter.
 * <p>
 * The work does not see what the surrounding transaction changed, and entities it returns must not be loaded further.
 */
@Component
public class InClub {

    private final ObjectProvider<EntityManagerFactory> entityManagerFactory;
    private final ObjectProvider<PlatformTransactionManager> transactionManager;

    public InClub(ObjectProvider<EntityManagerFactory> entityManagerFactory, ObjectProvider<PlatformTransactionManager> transactionManager) {
        this.entityManagerFactory = entityManagerFactory;
        this.transactionManager = transactionManager;
    }

    /** {@code tenantId} {@code null}: for no club. */
    public <T> T call(String tenantId, Supplier<T> work) {
        PlatformTransactionManager transactions = transactionManager.getIfAvailable();
        if (transactions == null || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return withOwnSession(tenantId, work);
        }
        TransactionTemplate suspended = new TransactionTemplate(transactions);
        suspended.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        return suspended.execute(status -> withOwnSession(tenantId, work));
    }

    private <T> T withOwnSession(String tenantId, Supplier<T> work) {
        EntityManagerFactory factory = entityManagerFactory.getIfAvailable();
        Object session = factory == null ? null : TransactionSynchronizationManager.unbindResourceIfPossible(factory);
        try (var club = TenantContext.enter(tenantId)) {
            return work.get();
        } finally {
            if (session != null) {
                TransactionSynchronizationManager.bindResource(factory, session);
            }
        }
    }
}
