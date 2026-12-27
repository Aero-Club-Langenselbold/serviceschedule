---
title: Setting up the winch book
summary: Ropes, kinds of incidents, questions, material and the texts in the logbook.
section: operations
order: 5
audience: winchBook
modules: WINCH
---
Maintenance and operations administrators find everything under {{t:nav.settings}} in the tab {{t:settings.tabs.winch}}. It is divided into the sections {{t:settings.sections.links}}, {{t:settings.sections.ropes}}, {{t:settings.sections.incidentTypes}} and {{t:settings.sections.texts}}.

## Links {#links}

- {{t:winch.settings.defectAircraft}}: Choose the equipment that is your winch. Only then does the winch book offer defects and checklists, and every day appears in the logbook of the winch.
- {{t:winch.settings.winchDriverServiceLabel}}: Members with this service may use the winch book. Without a choice only winch book administrators can.

## Ropes {#ropes}

Add, rename and sort the ropes. {{t:winch.settings.launchTotal}} is the counter of the rope. You can also set it yourself, for example when you start using the winch book. If the rope names change with the operating direction, the [position](help:operations/operations-settings#ropes) it belongs to is shown too.

## Retiring a rope {#retire}

When a rope is replaced, use {{t:winch.retire.action}}. The old rope is archived with its launches, incidents and time in use, and a new one with the same name starts at 0. The launches and incidents of the old rope can no longer be changed after that.

## Incidents and questions {#questions}

For every kind of incident you can add questions the winch driver answers when recording it: yes or no, text, number or choice. Required questions have to be answered. If you change the questions, earlier answers are kept.

Kinds that were already used are only hidden when you delete them.

## Material per incident {#materials}

Choose what an incident can be fixed with. Only this material is then offered when recording it. Without a choice it is the whole inventory.

## Texts in the logbook {#texts}

The templates are grouped by subject. A subject marked in red contains an error, and you can only save without errors.

The winch book writes its entries in the logbook from these templates. Words in curly brackets are placeholders, for the name of the rope for example. Anything in square brackets is left out if the detail is missing. Below every field you see the placeholders allowed and a preview.

> After saving, all earlier entries of the winch book in the logbook are rewritten with the new texts. Entries about retired ropes stay as they are.
