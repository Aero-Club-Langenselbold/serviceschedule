---
title: Mitgliederliste
summary: Mitglieder anlegen und pflegen, Dienste zuordnen und die Anzahl der Dienste festlegen.
section: members
order: 1
audience: members
---
![Die Mitgliederliste](members.png)

## Suchen und filtern {#filter}

Oben suchst du nach Name oder E-Mail-Adresse. {{t:participants.hideStatus}} blendet Mitglieder mit bestimmten Status aus, zum Beispiel Fördermitglieder. Dein Browser merkt sich die Auswahl.

## Mitglied anlegen und bearbeiten {#add}

{{t:nav.members.add}} öffnet das Formular. Bestehende Mitglieder bearbeitest du direkt in der Liste. Die E-Mail-Adresse verbindet das Mitglied mit seinem Benutzerkonto, sie muss also mit der Anmeldung übereinstimmen.

Meldet sich der Verein ohne Vereinsflieger an, zeigt die Liste den {{t:participants.registrationKey}}, den das Mitglied zum [Registrieren](help:login/register) braucht.

## Telefonnummern {#phone}

{{t:participants.mobileNumber}} und {{t:participants.phoneNumber}} kommen aus Vereinsflieger oder werden von Hand eingetragen. Nur Mitglieder- und Dienstplan-Admins sehen sie. Hat der Verein [WhatsApp eingerichtet](help:settings/administration#whatsapp), gehen Benachrichtigungen an die Mobilnummer. Nummern ohne Ländervorwahl gelten als deutsche und müssen mit 0 beginnen, andere mit + und Ländervorwahl.

## Wer steht im Dienstplan? {#schedule}

Jedes Mitglied mit mindestens einem Dienst. Beantwortet es einen Termin nicht, gilt die Standardantwort seines Status ([Einstellungen](help:settings/schedule#statuses)). Für einzelne Mitglieder kannst du sie überschreiben.

## Anzahl der Dienste {#ranges}

Je Dienst legst du fest, wie oft ein Mitglied pro Dienstplan mindestens und höchstens dran ist.

- Ein leeres Maximum heißt unbegrenzt.
- {{t:participants.range.onlyOnRequest}}: Das Mitglied wird nie automatisch eingeteilt, nur an Terminen, an denen es sich den Dienst wünscht.
- {{t:participants.range.bulk.open}} setzt die Werte eines Dienstes bei allen Mitgliedern, die ihn haben. Einzeln eingestellte Werte gehen dabei verloren.

Neu zugeordnete Dienste starten mit den Werten aus den [Einstellungen](help:settings/schedule#values).

## Löschen {#delete}

Die Verfügbarkeiten des Mitglieds werden gelöscht. In bestehenden Plänen bleibt sein Name stehen.
