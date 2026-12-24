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
5. Save. The photos are uploaded afterwards.

> The entry does not replace talking to each other: if an aircraft is no longer airworthy, tell the person in charge at once.

You can also report defects from a [checklist](help:operations/checklists#defect) and in the winch book.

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

Maintenance administrators assign defects, and those assigned are [notified](help:start/notifications). With {{t:maintenance.defect.reject}} they close a defect without a repair, which needs a reason. {{t:maintenance.defect.sign}} closes a finished or rejected defect for good. It is then locked until this is withdrawn.

{{t:maintenance.defect.createTask}} turns the defect into a task on the [board](help:maintenance/board).

## Editing and deleting {#delete}

The text can be changed by whoever reported the defect, those it is assigned to and maintenance administrators. It can be deleted by the reporter until it is accepted, and by maintenance administrators.
