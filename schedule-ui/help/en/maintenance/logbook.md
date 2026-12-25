---
title: Logbook
summary: Record what was repaired and maintained, by whom and with which material.
section: maintenance
order: 4
audience: member
modules: MAINTENANCE, DEFECTS, CHECKLISTS, WINCH
---
![The logbook](logbook.png)

## Writing an entry {#create}

1. Tap {{t:maintenance.logbook.add}} and choose the aircraft or equipment.
2. Choose the date and kind: {{t:maintenance.logbook.kinds.REPAIR}}, {{t:maintenance.logbook.kinds.MAINTENANCE}} or {{t:maintenance.logbook.kinds.INCIDENT}}. The date cannot be in the future.
3. Sum up the work under {{t:maintenance.logbook.summary}}. The details are for what others should know.
4. Add everybody who did the work under {{t:maintenance.logbook.performers}}, yourself included.
5. Enter the material used. Counted items are deducted from the [inventory](help:maintenance/inventory).
6. Link the defects this has fixed. {{t:maintenance.logbook.markDefectsDone}} reports them as done right away.
7. Add photos and save.

## Incidents without equipment {#incident}

Not everything that happens concerns an aircraft or equipment, e.g. a damaged fence. Choose {{t:maintenance.logbook.kinds.INCIDENT}} as the kind and {{t:maintenance.logbook.noAircraft}} as the equipment. Such entries have no defects and only material that fits everything. Above the list, {{t:maintenance.logbook.noAircraft}} shows only them.

## Editing and deleting {#change}

An entry can be edited and deleted by everybody who took part, whoever wrote it and maintenance administrators. Deleting books the material back.

## Entries of the winch book {#winch}

Every day of the [winch book](help:operations/winch) has its own entry in the logbook of the winch. It is created automatically and can only be changed in the winch book. {{t:maintenance.logbook.openWinchDay}} leads there.

The note {{t:maintenance.logbook.incompatibleMaterial}} means that parts which do not belong together were used for an incident. Please check this.

## Entries of the flight operations {#flight}

Every day with [flight operations](help:operations/flight-operations) has an entry {{t:maintenance.logbook.kinds.FLIGHT_OPS}} without equipment in the logbook, with the directions as its title and the flight directors as the people involved. It shows the course of the day and grows with every event; it cannot be changed. {{t:flightOps.protocol}} downloads the minutes, {{t:maintenance.logbook.openFlightOps}} opens the day.

## Changes and deletions {#changes}

The application writes an entry of the kind {{t:maintenance.logbook.kinds.CHANGE}} into the logbook of the equipment by itself when

- a checklist for the start or the end of operations is changed or deleted (changed items, approval required),
- a started checklist of today is discarded because its checklist was deleted and created anew (with what was ticked already),
- a defect is deleted (description, status, priority),
- a maintenance task is deleted (description, status and its checklist).

So it stays clear who changed what and when, even once the record itself is gone. Nobody can change or delete these entries. {{t:maintenance.logbook.kinds.CHANGE}} above the list shows only them.
