---
title: Aircraft and equipment
summary: Everything that is maintained, with workshop visits, tasks and open defects.
section: maintenance
order: 1
audience: member
modules: MAINTENANCE, DEFECTS, CHECKLISTS, WINCH
---
![The maintenance overview](maintenance.png)

## Overview {#list}

{{t:nav.maintenance.overview}} shows every aircraft, vehicle and piece of equipment as a card, with its photo at the top if one was added:

- current and planned workshop visits with their progress. Tapping one opens the [board](help:maintenance/board) of the visit.
- tasks outside a visit
- the number of open defects. Tapping it shows all defects of the equipment in the [defect book](help:maintenance/defects).
- {{t:maintenance.schema.map.open}} for aircraft with a schema: the open defects [on the drawing](help:maintenance/defects#map)
- the flight manual (the operating instructions for vehicles and equipment), if added

Completed visits can be shown as well. Maintenance and operations administrators change an aircraft or piece of equipment with the pencil right on its card. Maintenance administrators open the [{{t:nav.maintenance.defectOverview}}](help:maintenance/defects#overview) of all aircraft at the top.

> If your club does not use the module Maintenance, the page is called {{t:nav.maintenance.equipment}}. It then only shows the equipment, without tasks and visits, and is there for maintenance and operations administrators.

## Who may do what {#rights}

All members can work on tasks, report defects, write the logbook and book goods receipts. Creating, deleting and signing off is up to the maintenance administrators. Operations administrators look after aircraft and equipment too. These are members with the right {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}} and administrators.

## Adding aircraft or equipment {#create}

Maintenance and operations administrators tap {{t:maintenance.aircraft.add}}. The {{t:maintenance.aircraft.category}} decides which [templates](help:maintenance/templates) and spare parts fit. Always spell the type the same way for identical equipment, otherwise it is treated separately.

If the club uses the flight preparation, you also enter the [values for the course calculation](help:operations/flight-preparation-settings#aircraft) when you edit an aircraft.

## Photo and manual {#media}

Once the equipment is saved, editing it shows {{t:maintenance.media.photo}} and the manual below. Both are stored at once, not only with {{t:common.save}}.

- {{t:maintenance.media.uploadPhoto}}: the photo is shown above the registration in the [checklists](help:operations/checklists#open) and on the cards. A new one replaces the old one.
- {{t:maintenance.media.uploadManual}}: the manual as PDF, up to 50 MB.
- {{t:maintenance.media.manualLink}}: a link instead of the file, e.g. to the page of the manufacturer.

PDF and link exclude each other: what you add last replaces the other. All members can view the photo and the manual.

## Schema for defects {#schema}

For aircraft the edit dialog also has the {{t:maintenance.schema.title}}. A few details produce a uniform drawing from above, below and both sides, on which members mark the place of a defect (see [defect book](help:maintenance/defects#location)).

1. Under {{t:maintenance.schema.preset}} choose the design that fits best, or take over the schema of an identical aircraft with {{t:maintenance.schema.copyFrom}}.
2. Adjust the details to your aircraft: engine, tail, wing position, span, seats, landing gear, winglets, flaps and struts. The preview shows at once what it looks like.
3. Tap {{t:maintenance.schema.save}}.

The schema belongs to this very aircraft, not to its type: two aircraft of the same type can differ, for example by winglets. Marked places are kept when you change it or remove it with {{t:maintenance.schema.delete}}. Vehicles and other equipment have no schema.

![The schema of an aircraft](aircraft-schema.png)

> Deleting also removes all tasks, defects, workshop periods, logbook entries and checklists of the equipment.
