---
title: Super-Admins
summary: Die Rolle für den Betrieb der ganzen Anwendung und die Seite Plattform.
section: settings
order: 4
audience: super
---
## Was Super-Admins dürfen {#rights}

Super-Admins betreuen die Anwendung, nicht den Verein. Im Verein gibt die Rolle keine Rechte, dafür braucht es weiterhin {{t:users.roleNames.ROLE_ADMIN}} oder ein einzelnes Recht. Super-Admins

- verwalten auf der Seite [{{t:nav.platform}}](/platform) die Vereine und die anderen Super-Admins
- sehen alle Einträge unter [Bugs und Wünsche](help:start/requests#super) und setzen deren Status
- werden über neue Einträge benachrichtigt
- können einen [Admin-Zugang](help:login/admin#lost) zurücksetzen

Daten der Vereine, etwa ihre Mitglieder, zeigt die Plattform nicht. Musst du in einem Verein helfen, kannst du [als dieser Verein arbeiten](help:settings/super-admin#work-as-club).

Ob du die Rolle hast, siehst du in deinem Benutzerkonto oben rechts und unter [Meine Einstellungen](/profile). Andere sehen es nicht, auch nicht auf der Seite {{t:nav.users}}.

> Nutzen mehrere Vereine die Anwendung, gilt die Rolle nach der Anmeldung über Vereinsflieger nicht. Richte dir deshalb einen [Admin-Zugang](help:login/admin#own) ein und melde dich damit an.

## Vereine verwalten {#clubs}

![Die Vereine auf der Plattform](platform.png)

1. Tippe auf {{t:platform.clubs.add}}.
2. Gib Name und Kurzname ein. Die {{t:platform.clubs.slug}} wird vorgeschlagen und lässt sich später nicht mehr ändern.
3. Schalte die Module ein, die der Verein nutzt. Am Anfang ist keines an, mindestens eines muss es sein. Später änderst du das unter [Module](help:settings/super-admin#modules).
4. Speichere und lade danach den [ersten Admin](help:settings/super-admin#first-admin) ein.

Der neue Verein startet mit den gewählten Modulen und den üblichen Vorgaben, aber ohne Mitglieder. Ist {{t:platform.clubs.add}} ausgegraut, hast du dich nicht über den [Admin-Zugang](help:login/admin) angemeldet.

Mit {{t:platform.clubs.rename}} änderst du Name und Kurzname. Mit {{t:platform.clubs.disable}} kommt niemand mehr in den Verein, seine Daten bleiben erhalten. {{t:platform.clubs.enable}} macht das rückgängig. Der letzte aktive Verein lässt sich nicht sperren.

## Verein löschen {#delete}

Löschen kannst du nur einen gesperrten Verein und nur, wenn du dich über den [Admin-Zugang](help:login/admin) angemeldet hast.

1. Frage den Verein, ob er seine Daten noch braucht. Seine Admins können sie nur [exportieren](help:settings/administration#export), solange er nicht gesperrt ist.
2. Sperre den Verein mit {{t:platform.clubs.disable}}.
3. Tippe auf {{t:platform.deletion.button}} und gib zur Bestätigung den Namen des Vereins ein.
4. Tippe auf {{t:platform.deletion.plan}}. In der Liste steht ab jetzt, wann der Verein gelöscht wird.

Bis dahin kommt niemand hinein. Mit {{t:platform.deletion.cancel}} machst du es rückgängig, der Verein ist dann wieder gesperrt. Danach verschwinden alle seine Daten. Konten, die zu keinem anderen Verein gehören, werden unkenntlich gemacht. Nur Einträge der Bugliste bleiben stehen.

> Nach Ablauf der Frist gibt es keinen Weg zurück.

## Ersten Admin einladen {#first-admin}

1. Tippe beim Verein auf {{t:platform.clubs.administrator.button}} und gib die E-Mail-Adresse ein.
2. Tippe auf {{t:adminAccess.invitation.create}}.
3. Gib den Link persönlich weiter. Er wird nur einmal angezeigt, E-Mails verschickt die Anwendung nicht.

Über den Link richtet die Person ihren [Admin-Zugang](help:login/admin) ein. Wie es danach weitergeht, steht für sie unter [Erste Schritte für neue Vereine](help:settings/getting-started). Solange sich noch kein Admin angemeldet hat, kannst du die Einladung wiederholen, auch für jemand anderen. Danach lädt der Verein weitere Admins selbst ein. Gibst du deine eigene Adresse ein, bist du sofort Admin dieses Vereins.

## Module schalten {#modules}

Mit {{t:platform.modules.button}} legst du fest, welche Bereiche ein Verein nutzt. Alles andere ist für seine Mitglieder ausgeblendet.

1. Schalte die Module ein oder aus und speichere.
2. Schaltest du etwas ab, siehst du zuerst, wie viele Mitglieder dadurch welches Recht verlieren.
3. Bestätige mit {{t:platform.modules.switchOff}}.

Die Daten bleiben erhalten und sind nach dem Einschalten wieder da.

> Verlorene Rechte kommen nicht zurück. Ein Admin des Vereins muss sie neu vergeben.

## Als Verein arbeiten {#work-as-club}

Mit {{t:platform.work.button}} bekommst du für höchstens eine Stunde die Rechte eines Admins in diesem Verein. Du siehst dort alles, auch die Daten der Mitglieder. Nutze das nur, wenn der Verein deine Hilfe braucht.

- Unten steht die ganze Zeit, als welcher Verein du arbeitest. {{t:platform.work.leave}} bringt dich zurück auf die Plattform.
- Jeder Zugriff wird protokolliert. Die Admins des Vereins sehen das in ihren Einstellungen.
- Was du in dieser Zeit anlegst, kann im Verein ohne deinen Namen erscheinen, wenn du dort kein Mitglied bist.
- Persönliches wie Trophäen, Kiosk-PIN und Admin-Zugang gibt es solange nicht.

## Rolle vergeben {#grant}

Auf dem Tab {{t:platform.tabs.admins}} ernennst du weitere Super-Admins mit ihrer E-Mail-Adresse. Sie müssen schon ein Konto haben.

> Prüfe vorher, dass das Konto wirklich dieser Person gehört. Vereins-Admins können Konten für fremde E-Mail-Adressen anlegen.

Steht bei jemandem {{t:platform.admins.noAccess}}, erstelle mit {{t:adminAccess.invitation.button}} einen [Einmal-Link](help:login/admin#invitation) und gib ihn der Person. Damit legt sie Passwort und Authenticator-App selbst fest, auch wenn sie sich bisher nur über Vereinsflieger angemeldet hat. Hat jemand Passwort oder App verloren, setzt ein solcher Link den Zugang zurück. Dir selbst kannst du keinen erstellen.

Am besten haben mindestens zwei Super-Admins einen Admin-Zugang, damit einer dem anderen helfen kann.

## Schutz der Rolle {#protection}

Super-Admins können nicht gelöscht werden, und niemand kann sich als sie ausgeben. Mit {{t:platform.admins.revoke}} nimmst du anderen die Rolle, dir selbst nicht. So bleibt immer mindestens ein Super-Admin. Am Kiosk-Tablet gilt die Rolle nicht.

## Protokoll {#log}

Der Tab {{t:platform.tabs.log}} zeigt, wer wann einen Verein angelegt, umbenannt, gesperrt oder entsperrt, seine Module geändert, die Löschung eingeplant oder zurückgenommen, als Verein gearbeitet, einen ersten Admin eingeladen oder die Rolle vergeben hat. Die einzelnen Zugriffe beim Arbeiten als Verein stehen nur im [Protokoll des Vereins](help:settings/administration#log). Einträge lassen sich nicht löschen. Wird ein Verein gelöscht, verschwinden daraus nur die Angaben zu seinen Mitgliedern.
