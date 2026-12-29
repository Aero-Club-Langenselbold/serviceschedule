package de.ct.manager.schedule.flightprep.aviation;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Loads airspaces, airfields and reporting points of openAIP: every night for the clubs that use the module and have a
 * key, and when an administrator asks for it. A failure leaves the stored data as it is, the settings tell about it.
 * {@code schedule.aviation-import.cron}: default 04:20, {@code -} switches the job off.
 */
@Component
@Slf4j
public class AviationImport {

    private final OpenAipClient client;
    private final AviationStore store;
    private final InterfaceSettings settings;
    private final Tenants tenants;
    private final ModuleAccess modules;
    private final CurrentTenant currentTenant;
    private final TransactionTemplate transaction;
    /** The clubs being loaded right now. */
    private final Set<String> running = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AviationImport(OpenAipClient client, AviationStore store, InterfaceSettings settings, Tenants tenants, ModuleAccess modules, CurrentTenant currentTenant,
            PlatformTransactionManager transactions) {
        this.client = client;
        this.store = store;
        this.settings = settings;
        this.tenants = tenants;
        this.modules = modules;
        this.currentTenant = currentTenant;
        this.transaction = new TransactionTemplate(transactions);
    }

    @Scheduled(cron = "${schedule.aviation-import.cron:0 20 4 * * *}", zone = "${schedule.calendar.timezone:Europe/Berlin}")
    public void loadAll() {
        tenants.forEachActive("Loading the aviation data", () -> {
            if (modules.isActive(ClubModule.FLIGHT_PREPARATION)) {
                String club = currentTenant.id();
                if (running.add(club)) {
                    load(club);
                }
            }
        });
    }

    public boolean isRunning() {
        return running.contains(currentTenant.id());
    }

    /** In the background, it takes a while; {@code false} without a connection or while it is running already. */
    public boolean start() {
        String club = currentTenant.id();
        if (settings.connection(InterfaceKind.OPENAIP).isEmpty() || !running.add(club)) {
            return false;
        }
        executor.execute(() -> {
            try (var scope = TenantContext.enter(club)) {
                load(club);
            } catch (RuntimeException e) {
                log.error("The aviation data of the club {} could not be loaded", club, e);
            }
        });
        return true;
    }

    /** The club has to be in {@link #running}. */
    private void load(String club) {
        try {
            Optional<Connection> connection = settings.connection(InterfaceKind.OPENAIP);
            if (connection.isEmpty()) {
                return;
            }
            AviationData data = client.load(connection.get());
            // the key or address may have been taken back meanwhile
            if (!connection.equals(settings.connection(InterfaceKind.OPENAIP))) {
                return;
            }
            transaction.executeWithoutResult(status -> {
                store.replace(data);
                settings.succeeded(InterfaceKind.OPENAIP, true);
            });
            log.info("Aviation data of the club {}: {} airspaces, {} airfields, {} reporting points", club, data.airspaces().size(), data.airfields().size(), data.reportingPoints().size());
        } catch (InterfaceException e) {
            log.warn("The aviation data of the club {} could not be loaded: {}", club, e.error());
            settings.failed(InterfaceKind.OPENAIP, e.error());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            running.remove(club);
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
