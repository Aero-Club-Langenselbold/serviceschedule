---
title: Setting up the operations
summary: Flight directors and instructors, operating directions, sectors, contacts, documents and rope positions.
section: operations
order: 6
audience: operations
modules: CHECKLISTS, WINCH
---
Operations administrators find the operations settings under {{t:nav.settings}} in the tab {{t:settings.tabs.operations}}.

## Flight directors and flight instructors {#roles}

Like the winch drivers, flight directors and flight instructors are members with a certain service. Under {{t:settings.sections.roles}} you choose the services that count:

- {{t:settings.operations.flightDirectors}}: e.g. "Betriebsleiter" and "Flugleiter". Flight directors run the flight operations of the day.
- {{t:settings.operations.flightInstructors}}: e.g. "Fluglehrer". Flight instructors approve [checklists](help:operations/checklists), see the checklist archive and are notified when a checklist waits for approval. Only they can be set as flight instructor of the day in the [flight operations](help:operations/flight-operations#instructors).

The [import from Vereinsflieger](help:members/import) gives every member the services named like their functions. So add the services before the import. Whoever loses the service loses the role too.

> Operations administrators may always do everything flight directors and flight instructors may do.

## Operating directions {#directions}

Under {{t:settings.sections.directions}} you add the {{t:settings.operations.directions}}, e.g. "25" and "07". The flight director and the winch driver choose the direction of the day from them. The arrows change the order, {{t:common.save}} saves the whole list.

## Sectors {#sectors}

Below are the {{t:settings.operations.sectors}}. Only these sectors can be entered as released in the flight operations. A description helps to choose the right one.

> What the flight operations recorded keeps its names. Renaming or removing a direction or a sector changes no record.

## Contacts and emergency numbers {#contacts}

Under {{t:settings.sections.contacts}} you enter phone numbers, e.g. the ambulance or air traffic control. For every row choose whether it is an {{t:settings.operations.contactKinds.EMERGENCY}} or a {{t:settings.operations.contactKinds.CONTACT}}. Only flight directors and operations administrators see them in the flight operations, emergency numbers first.

## Documents {#documents}

Under {{t:settings.sections.documents}} you upload manuals and how-tos: PDF, Word, ODT, text, PNG or JPEG up to 50 MB. Give every document a title. Flight directors download them in the [flight operations](help:operations/flight-operations#contacts). You can change title and order later.

## Rope positions {#ropes}

Under {{t:settings.sections.ropePositions}} you add where the ropes can lie at the winch, e.g. "left" and "right". Below you assign every rope its position. It is then shown as e.g. "Rope left (fabric rope)".

If the left rope has another name depending on the operating direction, switch on {{t:settings.operations.followDirection}} and choose for every direction which name applies in which position. Launches, incidents, photos and remarks always belong to the position, only the name changes. {{t:settings.operations.countedAt}} sets the position where the previous count of a rope continues. The direction of the winch driver counts, without it the one of the flight director. Only one rope lies in a position.

> When you retire a rope, the new rope takes over its positions.
