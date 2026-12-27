package de.ct.manager.schedule.notification;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ResourceBundle;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import de.ct.manager.schedule.notification.NotificationDtos.NotificationResponse;

/**
 * A notification as plain text with the content the bell in the header shows ({@code notification-bell.vue}): what
 * happened and below it what it is about. In German, as the language of a recipient is only known to their browser.
 * Texts in {@code notification/messages_de.properties}.
 */
@Component
public class NotificationTexts {

    private static final Locale LOCALE = Locale.GERMANY;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy", LOCALE);
    private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy, HH:mm", LOCALE);

    private final ResourceBundle texts = ResourceBundle.getBundle("notification/messages", LOCALE);

    public String of(NotificationResponse notification) {
        String actor = notification.actor() == null || notification.actor().name() == null ? texts.getString("someone") : notification.actor().name();
        String status = notification.request() == null ? "" : texts.getString("status." + notification.request().status().name());
        // the name last: it may contain anything
        String title = texts.getString(notification.type().name()).replace("{status}", status).replace("{actor}", actor);
        String about = about(notification);
        return about == null ? title : title + "\n" + about;
    }

    /** The page a click in the bell opens ({@code notification-bell.vue}), as path within the application. */
    public String path(NotificationResponse notification) {
        if (notification.defect() != null) {
            return "/maintenance/defects?defect=" + encoded(notification.defect().id());
        }
        if (notification.checklist() != null) {
            return "/operations/checklists/" + encoded(notification.checklist().id());
        }
        if (notification.request() != null) {
            return "/request/list?request=" + encoded(notification.request().id());
        }
        if (notification.event() != null) {
            // the others open the page every member sees
            return "/events/" + encoded(notification.event().id()) + (NotificationService.REMINDERS.contains(notification.type()) ? "/manage" : "");
        }
        return null;
    }

    private static String encoded(String id) {
        return UriUtils.encode(id, StandardCharsets.UTF_8);
    }

    private String about(NotificationResponse notification) {
        if (notification.defect() != null) {
            return notification.defect().aircraftLabel() + " · " + notification.defect().title();
        }
        if (notification.checklist() != null) {
            return notification.checklist().registration() + " · " + texts.getString("kind." + notification.checklist().kind().name()) + " · "
                    + DAY.format(notification.checklist().date());
        }
        if (notification.request() != null) {
            return texts.getString("type." + notification.request().type().name()) + " · " + notification.request().headline();
        }
        if (notification.event() != null) {
            return notification.event().name() + "\n"
                    + (notification.event().question() != null ? notification.event().question() : DAY_AND_TIME.format(notification.event().startsAt()));
        }
        return null;
    }
}
