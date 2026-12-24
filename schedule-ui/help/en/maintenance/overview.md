---
title: Aircraft and equipment
summary: Everything that is maintained, with workshop visits, tasks and open defects.
section: maintenance
order: 1
audience: member
modules: MAINTENANCE, DEFECTS, LOGBOOK, CHECKLISTS, WINCH
---
![The maintenance overview](maintenance.png)

## Overview {#list}

{{t:nav.maintenance.overview}} shows every aircraft, vehicle and piece of equipment as a card, with its photo at the top if one was added:

- current and planned workshop visits with their progress. Tapping one opens the [board](help:maintenance/board) of the visit.
- tasks outside a visit
- open defects. Tapping them leads to the [defect book](help:maintenance/defects).
- the flight manual (the operating instructions for vehicles and equipment), if added

Completed visits can be shown as well.

> If your club does not use the module Maintenance, the page is called {{t:nav.maintenance.equipment}}. It then only shows the equipment, without tasks and visits, and is there for maintenance and operations administrators.

## Who may do what {#rights}

All members can work on tasks, report defects, write the logbook and book goods receipts. Creating, deleting and signing off is up to the maintenance administrators. Operations administrators look after aircraft and equipment too. These are members with the right {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}} and administrators.

## Adding aircraft or equipment {#create}

Maintenance and operations administrators tap {{t:maintenance.aircraft.add}}. The {{t:maintenance.aircraft.category}} decides which [templates](help:maintenance/templates) and spare parts fit. Always spell the type the same way for identical equipment, otherwise it is treated separately.

## Photo and manual {#media}

Once the equipment is saved, editing it shows {{t:maintenance.media.photo}} and the manual below. Both are stored at once, not only with {{t:common.save}}.

- {{t:maintenance.media.uploadPhoto}}: the photo is shown above the registration in the [checklists](help:operations/checklists#open) and on the cards. A new one replaces the old one.
- {{t:maintenance.media.uploadManual}}: the manual as PDF, up to 50 MB.
- {{t:maintenance.media.manualLink}}: a link instead of the file, e.g. to the page of the manufacturer.

PDF and link exclude each other: what you add last replaces the other. All members can view the photo and the manual.

> Deleting also removes all tasks, defects, workshop periods, logbook entries and checklists of the equipment.
