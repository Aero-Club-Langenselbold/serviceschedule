package de.ct.manager.schedule.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.maintenance.DefectStatus;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.notification.NotificationDtos.ChecklistRef;
import de.ct.manager.schedule.notification.NotificationDtos.DefectSummary;
import de.ct.manager.schedule.notification.NotificationDtos.EventRef;
import de.ct.manager.schedule.notification.NotificationDtos.NotificationResponse;
import de.ct.manager.schedule.notification.NotificationDtos.RequestRef;
import de.ct.manager.schedule.operations.ChecklistKind;
import de.ct.manager.schedule.operations.ChecklistStatus;
import de.ct.manager.schedule.request.RequestStatus;
import de.ct.manager.schedule.request.RequestType;

class NotificationTextsUnitTest {

    private final NotificationTexts texts = new NotificationTexts();

    private static NotificationResponse notification(NotificationType type, String actor, DefectSummary defect, ChecklistRef checklist, RequestRef request, EventRef event) {
        return new NotificationResponse("n", type, Instant.EPOCH, false, actor == null ? null : new Person("p", actor), defect, checklist, request, event);
    }

    private void expect(NotificationResponse notification, String text, String path) {
        assertThat(texts.of(notification)).isEqualTo(text);
        assertThat(texts.path(notification)).isEqualTo(path);
    }

    @Test
    void testTextAndLinkOfEveryKind() {
        expect(notification(NotificationType.DEFECT_ASSIGNED, "Muster, {status}", new DefectSummary("d1", "Riss", "a1", "D-1234", DefectStatus.OPEN), null, null, null),
                "Muster, {status} hat dir einen Mangel zugewiesen\nD-1234 · Riss", "/maintenance/defects?defect=d1");
        expect(notification(NotificationType.CHECKLIST_SUBMITTED, null, null,
                new ChecklistRef("c1", "a1", "D-1234", ChecklistKind.START, LocalDate.of(2026, 5, 3), ChecklistStatus.SUBMITTED), null, null),
                "Jemand hat eine Checkliste zur Freigabe bestätigt\nD-1234 · Betriebsbeginn · 03.05.2026", "/operations/checklists/c1");
        expect(notification(NotificationType.REQUEST_STATUS_CHANGED, "Muster, Eva", null, null, new RequestRef("r1", "Knopf", RequestType.FEATURE, RequestStatus.IN_PROGRESS), null),
                "Muster, Eva hat deinen Eintrag auf „In Bearbeitung“ gesetzt\nFeature · Knopf", "/request/list?request=r1");
        LocalDateTime start = LocalDateTime.of(2027, 3, 5, 19, 0);
        expect(notification(NotificationType.EVENT_POLL_OPENED, null, null, null, null, new EventRef("e1", "Versammlung", start, "Entlastung?")),
                "Eine Abstimmung ist offen: Gib deine Stimme ab\nVersammlung\nEntlastung?", "/events/e1");
        expect(notification(NotificationType.EVENT_NOT_ENDED, null, null, null, null, new EventRef("e1", "Versammlung", start, null)),
                "Eine Veranstaltung wurde noch nicht beendet\nVersammlung\nFr., 05.03.2027, 19:00", "/events/e1/manage");
    }

    @Test
    void testEveryKindHasAText() {
        for (NotificationType type : NotificationType.values()) {
            assertThat(texts.of(notification(type, "A", null, null, new RequestRef("r", "H", RequestType.BUG, RequestStatus.OPEN), null))).as(type.name()).isNotBlank();
        }
        for (RequestStatus status : RequestStatus.values()) {
            assertThat(texts.of(notification(NotificationType.REQUEST_STATUS_CHANGED, "A", null, null, new RequestRef("r", "H", RequestType.BUG, status), null))).isNotBlank();
        }
    }
}
