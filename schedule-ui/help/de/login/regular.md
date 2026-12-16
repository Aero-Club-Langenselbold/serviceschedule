---
title: Anmelden
summary: So kommst du in die Anwendung, mit Vereinsflieger oder mit einem eigenen Passwort.
section: login
order: 1
audience: member
public: true
---
![Das Anmeldefenster](login.png)

## Welche Anmeldung gilt bei uns? {#which}

Der Verein entscheidet, wie sich die Mitglieder anmelden. Du erkennst es am Anmeldefenster: Steht unter dem Passwort eine Sicherheitsfrage, meldest du dich mit deinem Vereinsflieger-Konto an. Sonst gilt das Passwort, das du bei der Registrierung festgelegt hast.

Hast du vor der Anmeldung schon eine bestimmte Seite geöffnet, zum Beispiel über einen Link oder einen QR-Code, landest du nach der Anmeldung dort, sonst auf der Startseite.

## Mit Vereinsflieger anmelden {#vereinsflieger}

1. Wähle oben {{t:login.modes.regular}}.
2. Gib unter {{t:login.username}} und {{t:login.password}} die Zugangsdaten deines Vereinsflieger-Kontos ein.
3. Beantworte die Sicherheitsfrage des Vereins. Groß- und Kleinschreibung ist egal. Die Antwort erfährst du im Verein.
4. Nutzt dein Vereinsflieger-Konto die Zwei-Faktor-Anmeldung, gib auch den aktuellen Code ein: {{t:login.authSecret}}. Sonst bleibt das Feld leer.
5. Tippe auf {{t:login.submit}}.

> Dein Passwort wird nur zur Anmeldung an Vereinsflieger weitergegeben und hier nicht gespeichert. Ändern oder zurücksetzen kannst du es nur bei Vereinsflieger.

## Mit eigenem Passwort anmelden {#local}

Ohne Vereinsflieger meldest du dich mit deiner E-Mail-Adresse und deinem Passwort an. Beim ersten Mal musst du dich [registrieren](help:login/register).

## Wenn mehrere Vereine die Anwendung nutzen {#clubs}

Nutzt nur dein Verein die Anwendung, wirst du nie nach dem Verein gefragt. Sonst gilt:

- **Mit eigenem Passwort:** Melde dich an wie beschrieben. Bist du in mehreren Vereinen Mitglied, wählst du danach den Verein. Das Gerät merkt sich die Wahl und öffnet beim nächsten Mal gleich diesen Verein.
- **Mit Vereinsflieger:** Tippe auf {{t:login.club.withVereinsflieger}} und wähle zuerst den Verein. Erst dann erscheint seine Sicherheitsfrage. Mit {{t:login.club.withPassword}} kommst du zurück.

Wie du später wechselst, steht unter [Verein wechseln](help:start/profile#club).

## Wenn es nicht klappt {#problems}

- **{{t:error.credentials}}:** Benutzername, Passwort, Antwort oder Code stimmen nicht. Der Code gilt nur kurz, warte im Zweifel auf den nächsten.
- **Kein Vereinsmitglied zugeordnet:** Deine E-Mail-Adresse bei Vereinsflieger steht nicht in der Mitgliederliste des Vereins. Wende dich an die Administratoren.
- **Anmeldung nicht vollständig eingerichtet:** Das können nur die Administratoren beheben. Sie kommen über die [Admin-Anmeldung](help:login/admin) hinein.

Am gemeinsamen Tablet des Vereins geht es schneller mit der [Kiosk-Anmeldung](help:login/kiosk).
