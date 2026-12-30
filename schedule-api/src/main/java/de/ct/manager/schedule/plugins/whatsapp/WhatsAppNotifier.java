package de.ct.manager.schedule.plugins.whatsapp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.plugins.whatsapp.WhatsAppSettings.Gateway;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends notifications by WhatsApp to the members with a mobile number who did not switch it off, if the club has a gateway. In the background
 * after the commit: nobody waits for the gateway, and its failures never break what caused the notification. Neither
 * numbers nor texts are logged.
 */
@Component
@Slf4j
public class WhatsAppNotifier {

    /** After so many messages in a row the gateway did not answer, the rest is given up. */
    private static final int MAX_FAILURES = 3;

    /** A text for an account with the page it is about ({@code path} within the application, may be {@code null}); the mobile number comes from the member with its e-mail address. */
    public record Message(String userId, String email, String text, String path) {

        @Override
        public String toString() {
            return "Message[userId=" + userId + "]";
        }
    }

    private final WhatsAppSettings settings;
    private final WhatsAppClient client;
    private final UserRepository userRepository;
    private final ParticipantRepository participantRepository;
    private final Tenants tenants;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public WhatsAppNotifier(WhatsAppSettings settings, WhatsAppClient client, UserRepository userRepository, ParticipantRepository participantRepository,
            Tenants tenants) {
        this.settings = settings;
        this.client = client;
        this.userRepository = userRepository;
        this.participantRepository = participantRepository;
        this.tenants = tenants;
    }

    /**
     * {@code tenantId}: the club the notifications belong to; {@code null} for the ones of the bug list, which go through
     * the first club of the recipient that can send them.
     */
    public void sendAfterCommit(String tenantId, List<Message> messages) {
        if (messages.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(() -> deliver(tenantId, messages));
                }
            });
        } else {
            executor.execute(() -> deliver(tenantId, messages));
        }
    }

    private void deliver(String tenantId, List<Message> messages) {
        try {
            List<Message> open = new ArrayList<>(messages);
            for (String club : tenantId == null ? tenants.activeIds() : List.of(tenantId)) {
                if (open.isEmpty()) {
                    return;
                }
                try (var scope = TenantContext.enter(club)) {
                    deliverInClub(club, open);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.warn("Notifications could not be sent by WhatsApp", e);
        }
    }

    /** One after the other, and takes the messages this club is responsible for off the list. */
    private void deliverInClub(String club, List<Message> open) throws InterruptedException {
        Optional<Gateway> gateway = settings.gateway();
        if (gateway.isEmpty()) {
            return;
        }
        int sent = 0;
        int refused = 0;
        int failures = 0;
        for (Iterator<Message> messages = open.iterator(); messages.hasNext() && failures < MAX_FAILURES;) {
            Message message = messages.next();
            Optional<String> number = numberOf(message);
            if (number.isEmpty()) {
                continue;
            }
            messages.remove();
            try {
                int status = client.send(gateway.get(), number.get(), withLink(message, gateway.get(), club));
                failures = 0;
                if (status >= 200 && status < 300) {
                    sent++;
                } else {
                    refused++;
                    log.warn("The WhatsApp gateway of the club {} answered {}", club, status);
                }
            } catch (IOException e) {
                failures++;
                log.warn("The WhatsApp gateway of the club {} did not answer: {}", club, e.toString());
            }
        }
        if (failures >= MAX_FAILURES) {
            log.error("The WhatsApp gateway of the club {} does not answer, the other messages are not sent", club);
        }
        log.info("Notifications by WhatsApp in the club {}: {} sent, {} refused", club, sent, refused);
    }

    /** With several clubs the link names its one, so the sign in page chooses it ({@code useSignInReturn.ts}). */
    private String withLink(Message message, Gateway gateway, String club) {
        if (message.path() == null || gateway.appUrl() == null) {
            return message.text();
        }
        String link = gateway.appUrl() + message.path();
        return message.text() + "\n" + (tenants.isShared() ? link + (link.contains("?") ? "&" : "?") + "club=" + club : link);
    }

    private Optional<String> numberOf(Message message) {
        if (userRepository.findMember(message.userId()).filter(User::isWhatsAppNotifications).isEmpty()) {
            return Optional.empty();
        }
        return participantRepository.findFirstByEmailIgnoreCase(message.email()).map(Participant::getMobileNumber).flatMap(WhatsAppNumber::international);
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
