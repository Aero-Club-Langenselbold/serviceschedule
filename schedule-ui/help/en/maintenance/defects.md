---
title: Defect book
summary: Report, assign, fix and accept defects.
section: maintenance
order: 3
audience: member
modules: DEFECTS
---
![The defect book](defects.png)

## Reporting a defect {#report}

1. Tap {{t:maintenance.defect.add}}.
2. Choose the aircraft or equipment. The winch and vehicles are included.
3. Describe briefly what is wrong and where exactly. If it fits, choose a {{t:maintenance.classification.name}}, for example paint damage, unclear or pilot information. It presets the {{t:maintenance.priority.name}}; change it if needed.
4. Take a photo: on phones and tablets {{t:photos.take}} opens the camera directly, {{t:photos.choose}} takes a picture that is already on the device.
5. If the aircraft has a schema, mark the place under {{t:maintenance.schema.location.title}}: tap it in the drawing, switch the view for the underside and the sides, and use {{t:maintenance.schema.zoomIn}} to hit small parts more precisely. Grey dots are other open defects, so you see whether the place has already been reported. Marking is optional.
6. Save. The photos are uploaded afterwards.

> The entry does not replace talking to each other: if an aircraft is no longer airworthy, tell the person in charge at once.

You can also report defects from a [checklist](help:operations/checklists#defect) and in the winch book.

## Place on the aircraft {#location}

On aircraft with a schema the defect shows its place in the drawing and in words, for example "Left wing · Bottom · near the tip". Every member can add or correct it until sign-off: {{t:maintenance.schema.location.mark}} or {{t:maintenance.schema.location.change}} opens the drawing, {{t:maintenance.schema.location.remove}} takes the mark away. Every change is listed in the activity.

Maintenance and operations administrators create the schema with the [aircraft](help:maintenance/overview#schema). If it changes later, marked places are kept; if a part no longer exists, the place is shown approximately and says so.

## Damage map {#map}

When you filter by an aircraft with a schema, {{t:maintenance.schema.map.show}} switches from the list to the {{t:maintenance.schema.map.title}}: every open defect with a place at a glance, coloured by priority. The number on each view tells how many dots it holds; the map opens the view with the most. Filter by {{t:maintenance.classification.name}} if needed, for example paint damage only. Tapping a dot opens the defect. Below, the map tells how many open defects have no place yet.

![The damage map](defect-map.png)

## Overview of all aircraft {#overview}

In the {{t:nav.maintenance.defectOverview}} (menu {{t:nav.maintenance.menu}}) maintenance administrators see every aircraft with all four views side by side and all its open defects on them. Tapping a dot opens the defect, where you work on it as in the defect book.

Defects without a marked place are listed below the drawing: open them and add the place with {{t:maintenance.schema.location.mark}}. If an aircraft has no schema yet, create it right there with {{t:maintenance.schema.overview.createSchema}}. Vehicles and other equipment are only in the defect book.

![The defect overview](defect-overview.png)

## Classifications {#classification}

A {{t:maintenance.classification.name}} tells what kind of defect it is. It is optional, a defect has at most one. Each presets a {{t:maintenance.priority.name}} when reporting: paint damage {{t:maintenance.priority.LOW}}, for example, something unclear {{t:maintenance.priority.HIGH}}. The priority stays the defect's own and can be changed at any time.

Maintenance administrators keep the list with {{t:maintenance.classification.title}} at the top of the defect book: change names, choose the priority, set the order, add new ones or remove them. A removed classification disappears from its defects, their priority stays.

## Finding defects {#filter}

Filter by aircraft or equipment and by state. {{t:maintenance.defects.filter.CLOSED}} shows finished and rejected defects nobody has accepted yet. {{t:maintenance.defects.onlyMine}} shows what is assigned to you.

## Working on a defect {#work}

Everybody may work on every defect:

- {{t:maintenance.defect.start}}: You take care of it.
- {{t:maintenance.defect.markDone}}: The defect is fixed.
- {{t:maintenance.defect.reopen}}: It is still there after all.

Add questions and findings as comments, add more photos under {{t:maintenance.defect.photos}} and enter the material used. Photos can be deleted by whoever uploaded them and by the maintenance administrators; after sign-off they stay as they are. {{t:maintenance.logbook.document}} starts an entry in the [logbook](help:maintenance/logbook) that is linked to the defect.

When a defect is finished or rejected and no logbook entry documents it yet, one is created automatically: today, as a repair, with the title of the defect, your comment and you as the one who did the work. You can add to it in the logbook afterwards.

## Assigning, rejecting, accepting {#admin}

All maintenance administrators and administrators are notified of new defects assigned to nobody. Maintenance administrators assign defects, and those assigned are [notified](help:start/notifications). With {{t:maintenance.defect.reject}} they close a defect without a repair, which needs a reason. {{t:maintenance.defect.sign}} closes a finished or rejected defect for good. It is then locked until this is withdrawn.

{{t:maintenance.defect.createTask}} turns the defect into a task on the [board](help:maintenance/board).

## Editing and deleting {#delete}

The text can be changed by whoever reported the defect, those it is assigned to and maintenance administrators. It can be deleted by the reporter until it is accepted, and by maintenance administrators.
