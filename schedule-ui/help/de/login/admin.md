---
title: Admin-Zugang
summary: Anmeldung für Administratoren mit eigenem Passwort und Authenticator-App, unabhängig von Vereinsflieger.
section: login
order: 4
audience: admin
public: true
---
## Wozu? {#purpose}

Der Admin-Zugang funktioniert auch dann, wenn Vereinsflieger nicht erreichbar ist oder der hinterlegte API-Key nicht mehr gilt. Richte ihn ein, bevor du ihn brauchst. Er steht Administratoren und Super-Admins offen.

## Selbst einrichten {#own}

1. Melde dich wie gewohnt an und öffne {{t:nav.profile}} (Benutzerkonto oben rechts).
2. Tippe bei {{t:adminAccess.title}} auf {{t:adminAccess.setup}}.
3. Wähle ein Passwort mit mindestens 12 Zeichen.
4. Scanne den QR-Code mit einer Authenticator-App und gib den Code ein, den die App anzeigt.
5. Tippe auf {{t:adminAccess.save}}.

Mit {{t:adminAccess.change}} tauschst du später das Passwort oder die App. Dafür brauchst du das aktuelle Passwort und einen aktuellen Code.

## Anmelden {#login}

Unten im Anmeldefenster führt {{t:login.admin.link}} zur Admin-Anmeldung. Gib E-Mail-Adresse, Passwort und den Code der App ein. Jeder Code gilt nur einmal. Nach fünf Fehlversuchen ist die Anmeldung 15 Minuten gesperrt.

Nutzen mehrere Vereine die Anwendung, wählst du zuerst den Verein, den du verwaltest. {{t:login.admin.platform}} ist für Super-Admins, die keinen Verein öffnen wollen.

## Link für andere Administratoren {#invitation}

Auf der Seite {{t:nav.users}} erzeugst du mit {{t:adminAccess.invitation.button}} einen Link für einen anderen Administrator:

1. Tippe auf {{t:adminAccess.invitation.create}}.
2. Kopiere den Link und gib ihn persönlich auf einem sicheren Weg weiter. Er wird nur dieses eine Mal angezeigt, die Anwendung verschickt keine E-Mails.

Super-Admins erstellen Links für andere Super-Admins auf der [Plattform](help:settings/super-admin#grant).

Der Link gilt 72 Stunden und nur einmal. Links von Administratoren richten nur einen neuen Zugang ein. Einen vorhandenen Zugang zurücksetzen kann nur der Link eines Super-Admins. Auch wer zu mehreren Vereinen gehört, braucht den Link eines Super-Admins.

> Wer den Link öffnet, kann den Zugang einrichten. Schicke ihn nicht in eine Gruppe.

## Einen Link einlösen {#setup}

Öffne den Link, lege dein Passwort fest, scanne den QR-Code und gib den Code aus der App ein. Mit {{t:login.setup.submit}} bist du gleich angemeldet. Meldet die Seite, dass der Link ungültig ist, lass dir einen neuen geben.

Hast du schon einen Admin-Zugang in einem anderen Verein, behältst du Passwort und App. Tippe auf {{t:login.setup.toLogin}} und melde dich damit an. Erst danach öffnet dein Zugang auch diesen Verein.

## Passwort oder App verloren {#lost}

Ein Super-Admin kann deinen Zugang über einen Link zurücksetzen. Solange die normale Anmeldung funktioniert, kommst du auch damit hinein.
