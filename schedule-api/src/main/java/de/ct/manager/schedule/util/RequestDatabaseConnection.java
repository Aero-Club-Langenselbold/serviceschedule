package de.ct.manager.schedule.util;

import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManagerFactory;

/**
 * The Hibernate session of a request keeps its database connection until the answer is complete. A request that waits for
 * something else (a live channel, another server) gives it back before, else a few of them would take the whole pool.
 */
@Component
public class RequestDatabaseConnection {

    private final EntityManagerFactory entityManagerFactory;

    public RequestDatabaseConnection(EntityManagerFactory entityManagerFactory) {
        this.entityManagerFactory = entityManagerFactory;
    }

    /** Afterwards the request must not read with JPA any more, except in a session of its own ({@code InClub}). Never within a transaction. */
    public void release() {
        // closed and not only left alone, so a check of the access may read with it before
        if (TransactionSynchronizationManager.getResource(entityManagerFactory) instanceof EntityManagerHolder holder) {
            EntityManagerFactoryUtils.closeEntityManager(holder.getEntityManager());
        }
    }
}
