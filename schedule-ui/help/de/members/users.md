---
title: Benutzer, Rollen und Rechte
summary: Wer die Anwendung nutzen darf und wer was verwaltet.
section: members
order: 3
audience: admin
---
![Benutzer mit ihren Rechten](users.png)

## Benutzer und Mitglieder {#difference}

Ein Benutzer ist ein Konto, mit dem sich jemand anmeldet. Ein Mitglied steht in der [Mitgliederliste](help:members/list). Beide gehören zusammen, wenn die E-Mail-Adresse gleich ist.

Beim [Import](help:members/import#accept) bekommt jedes Mitglied automatisch einen Benutzer. {{t:users.pending}} heißt: Die Person hat die Anwendung noch nie benutzt. Sie meldet sich über Vereinsflieger an oder [registriert](help:login/register) sich mit ihrem Schlüssel.

## Benutzer hinzufügen {#add}

Mit {{t:users.add.title}} legst du jemanden an, bevor er sich das erste Mal anmeldet:

- **Mitglied:** Die E-Mail-Adresse muss in der Mitgliederliste stehen.
- **Administrator:** Wähle {{t:users.add.asAdmin}}. Die Person muss nicht in der Mitgliederliste stehen. Erzeuge ihr danach einen [Link](help:login/admin#invitation) für den Admin-Zugang.

## Rechte vergeben {#permissions}

Alle Änderungen gelten sofort. {{t:users.roleNames.ROLE_ADMIN}} darf alles im Verein. Für einzelne Bereiche reicht ein Recht:

- {{t:users.permissionNames.PERMISSION_SCHEDULE_MANAGE}}: Dienste, Dienstpläne, Mitglieder und deren Einstellungen
- {{t:users.permissionNames.PERMISSION_MEMBER_MANAGE}}: Mitgliederliste, Import und Rollen der Windenausbildung
- {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}}: Flugzeuge, Aufgaben, Vorlagen, Abnahmen, Inventar und Windenbuch
- {{t:users.permissionNames.PERMISSION_OPERATIONS_MANAGE}}: Checklisten freigeben, Archiv, Windenbuch und Windenausbildung
- {{t:users.permissionNames.PERMISSION_EVENT_MANAGE}}: Veranstaltungen des Vereins und ihre Einstellungen
- {{t:users.permissionNames.PERMISSION_FLIGHT_PREPARATION_MANAGE}}: Adressen und Keys der Flugvorbereitung
- {{t:users.permissionNames.PERMISSION_ALARM_MANAGE}}: Ereignisprotokoll der Alarmanlage

Den eigenen Administrator-Status kannst du nicht entziehen.

> Ohne Vereinsflieger kannst du Rechte erst vergeben, wenn sich das Mitglied registriert hat.

## Als jemand anderes ansehen {#impersonate}

{{t:users.impersonate}} zeigt dir die Anwendung so, wie dieser Benutzer sie sieht, zum Beispiel um bei einer Frage zu helfen. Was du dabei einträgst, zählt als seine Eingabe. Unter {{t:nav.profile}} kannst du auch seine [Nachrichten per WhatsApp](help:start/profile#whatsapp) ein- oder ausschalten; das gilt für alle seine Vereine. Mit {{t:nav.stopImpersonation}} oben in der Kopfzeile kehrst du zurück.

## Admin-Zugang {#access}

Für andere Administratoren erzeugst du hier einen [Link](help:login/admin#invitation), mit dem sie ihren Admin-Zugang einrichten.

## Trophäen {#achievements}

Das Fenster zeigt, welche Trophäen ein Benutzer hat und wofür es jede gibt. Du kannst eine von Hand vergeben oder eine versehentlich vergebene zurücknehmen.

## Benutzer löschen {#delete}

Die Person gehört danach nicht mehr zum Verein und kann sich hier nicht mehr anmelden. Ihr Konto wird unkenntlich gemacht, wenn sie es nirgends sonst in der Anwendung braucht. Ihre Einträge in Checklisten, Windenbuch und Wartung bleiben mit ihrem Namen erhalten. Administratoren und das eigene Konto lassen sich nicht löschen.

> Benutzer ohne Eintrag in der Mitgliederliste werden jede Nacht automatisch gelöscht, ausgenommen die von Administratoren.
