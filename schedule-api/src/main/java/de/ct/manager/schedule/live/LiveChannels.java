package de.ct.manager.schedule.live;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.TenantContext;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Open connections to pages that follow something live (server-sent events). Only signals go through them ("the list
 * changed"), never names or other data: the page then asks the ordinary endpoints, which check club, module and rights.
 * <p>
 * Every channel starts with the signal {@value #CONNECTED}, sends a sign of life while nothing happens (proxies close
 * quiet connections) and ends after some minutes, at the latest with the token of the session. The page connects anew,
 * so whoever lost their access is out then.
 */
@Component
public class LiveChannels {

    public static final String CONNECTED = "connected";

    private record Topic(String tenantId, String name) {
    }

    private record Signal(String name, String data) {
    }

    /** Ends the channel. */
    private static final Signal END = new Signal("", "");

    private final Map<Topic, Set<BlockingQueue<Signal>>> channels = new ConcurrentHashMap<>();
    private final JwtUtils jwtUtils;
    private final EntityManagerFactory entityManagerFactory;
    private final Duration heartbeat;
    private final Duration duration;
    private volatile boolean stopped;

    public LiveChannels(JwtUtils jwtUtils, EntityManagerFactory entityManagerFactory,
            @Value("${app.liveHeartbeatMs:15000}") long heartbeatMs, @Value("${app.liveDurationMs:300000}") long durationMs) {
        this.jwtUtils = jwtUtils;
        this.entityManagerFactory = entityManagerFactory;
        this.heartbeat = Duration.ofMillis(heartbeatMs);
        this.duration = Duration.ofMillis(durationMs);
    }

    /**
     * Answers the request with a channel for a topic of the current club. Check the access before and call this last: the
     * Hibernate session of the request is closed here.
     */
    public ResponseEntity<SseEmitter> open(String topicName, HttpServletRequest request) {
        Duration left = Duration.between(Instant.now(), jwtUtils.getExpiration(AuthTokenFilter.parseJwt(request)));
        SseEmitter emitter = new SseEmitter(Math.max(1, (left.compareTo(duration) < 0 ? left : duration).toMillis()));
        releaseDatabaseConnection();
        Topic topic = new Topic(TenantContext.current(), topicName);
        BlockingQueue<Signal> signals = new LinkedBlockingQueue<>();
        signals.add(new Signal(CONNECTED, ""));

        emitter.onTimeout(emitter::complete);
        emitter.onCompletion(() -> {
            remove(topic, signals);
            signals.add(END);
        });
        channels.compute(topic, (key, open) -> {
            Set<BlockingQueue<Signal>> all = open == null ? ConcurrentHashMap.newKeySet() : open;
            all.add(signals);
            return all;
        });
        if (stopped) {
            signals.add(END);
        }
        // a thread for each, so that a device that stopped reading holds up nobody else
        Thread.ofVirtual().name("live-" + topicName).start(() -> write(emitter, signals));

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .cacheControl(CacheControl.noStore())
                // nginx passes every signal on at once instead of collecting them
                .header("X-Accel-Buffering", "no")
                .body(emitter);
    }

    /** Sends a signal to every open channel of a topic of the current club. Inside a transaction use {@link #sendAfterCommit}, else the pages ask too early. */
    public void send(String topicName, String signal, String data) {
        send(new Topic(TenantContext.current(), topicName), new Signal(signal, data));
    }

    /** Sends the signal once the running transaction is committed, never if it fails; without one at once. */
    public void sendAfterCommit(String topicName, String signal, String data) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            send(topicName, signal, data);
            return;
        }
        Topic topic = new Topic(TenantContext.current(), topicName);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send(topic, new Signal(signal, data));
            }
        });
    }

    private void send(Topic topic, Signal signal) {
        channels.getOrDefault(topic, Set.of()).forEach(signals -> signals.add(signal));
    }

    /** The server waits for running requests when it stops, so the channels must not stay open. */
    @EventListener(ContextClosedEvent.class)
    void stop() {
        stopped = true;
        channels.values().forEach(open -> open.forEach(signals -> signals.add(END)));
    }

    /**
     * The Hibernate session of a request keeps its connection until the answer is complete, which is minutes here: a few
     * channels would take the whole pool. Closed and not only left alone, so a check of the access may read with it.
     */
    private void releaseDatabaseConnection() {
        if (TransactionSynchronizationManager.getResource(entityManagerFactory) instanceof EntityManagerHolder holder) {
            EntityManagerFactoryUtils.closeEntityManager(holder.getEntityManager());
        }
    }

    private void write(SseEmitter emitter, BlockingQueue<Signal> signals) {
        try {
            while (true) {
                Signal signal = signals.poll(heartbeat.toMillis(), TimeUnit.MILLISECONDS);
                if (signal == END) {
                    emitter.complete();
                    return;
                }
                emitter.send(signal == null ? SseEmitter.event().comment("") : SseEmitter.event().name(signal.name()).data(signal.data()));
            }
        } catch (IOException | IllegalStateException e) {
            // the page was closed or the channel ended meanwhile; onCompletion tidies up
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void remove(Topic topic, BlockingQueue<Signal> signals) {
        channels.computeIfPresent(topic, (key, open) -> {
            open.remove(signals);
            return open.isEmpty() ? null : open;
        });
    }
}
