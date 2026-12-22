---
title: Logbook
summary: Record what was repaired and maintained, by whom and with which material.
section: maintenance
order: 4
audience: member
modules: LOGBOOK
---
![The logbook](logbook.png)

## Writing an entry {#create}

1. Tap {{t:maintenance.logbook.add}} and choose the aircraft or equipment.
2. Choose the date and kind: {{t:maintenance.logbook.kinds.REPAIR}} or {{t:maintenance.logbook.kinds.MAINTENANCE}}. The date cannot be in the future.
3. Sum up the work under {{t:maintenance.logbook.summary}}. The details are for what others should know.
4. Add everybody who did the work under {{t:maintenance.logbook.performers}}, yourself included.
5. Enter the material used. Counted items are deducted from the [inventory](help:maintenance/inventory).
6. Link the defects this has fixed. {{t:maintenance.logbook.markDefectsDone}} reports them as done right away.
7. Add photos and save.

## Editing and deleting {#change}

An entry can be edited and deleted by everybody who took part, whoever wrote it and maintenance administrators. Deleting books the material back.

## Entries of the winch book {#winch}

Every day of the [winch book](help:operations/winch) has its own entry in the logbook of the winch. It is created automatically and can only be changed in the winch book. {{t:maintenance.logbook.openWinchDay}} leads there.

The note {{t:maintenance.logbook.incompatibleMaterial}} means that parts which do not belong together were used for an incident. Please check this.
