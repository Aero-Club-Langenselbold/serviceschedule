---
title: Checklists
summary: Tick off the start and end of operations together, for each aircraft and piece of equipment.
section: operations
order: 1
audience: member
modules: CHECKLISTS
---
![A checklist of today](checklist.png)

## Opening a checklist {#open}

Open {{t:nav.operations.checklists}} and tap {{t:operations.overview.open}} at the aircraft or equipment. The QR code on the equipment is quicker: it always leads to the checklist of the current day.

The photo of the equipment is shown above its registration, and a button next to it opens the flight manual or the operating instructions, if they were added.

## Colours of the cards {#colors}

The colour of a card shows how far the checklist for {{t:operations.kind.START}} is today:

- red: not started yet
- orange: in progress
- blue: confirmed, waiting for approval
- green: approved, or confirmed for a checklist without approval

The checklist for {{t:operations.kind.END}} does not colour the card. Equipment without a checklist for {{t:operations.kind.START}} stays white.

## Filling it in {#fill}

1. Answer every item with {{t:operations.result.OK}} or {{t:operations.result.NOT_OK}}. Add a remark if needed.
2. Once all items are checked, tap {{t:operations.checklist.submit}}.

You do not have to start the checklist first. Until somebody fills in the first item it is {{t:operations.today.notStarted}}; whoever does is recorded as the recorder, and it is in progress.

Several people can help at the same time. Every item shows who checked it. Depending on the checklist, an operations administrator or a flight instructor then approves it.

Only the checklist of today can be filled in. Every day there is one for {{t:operations.kind.START}} and one for {{t:operations.kind.END}} per piece of equipment, if they were set up.

## Who approves? {#instructor}

If the checklist needs approval, {{t:operations.checklist.instructor}} is shown below the items. If a flight instructor is set in the [flight operations](help:operations/flight-operations#instructors), they are preselected; you can choose another one. If none is set, choose your flight instructor yourself.

Confirming assigns the checklist to this flight instructor, and only they are notified. If you leave it at {{t:operations.checklist.noInstructor}}, all flight instructors, operations administrators and administrators are notified. All of them can approve the checklist in any case.

## A defect during the check {#defect}

Above the checklist you see the {{t:operations.openDefects.title}} of the equipment, the most important first. So you already know while checking what has been reported and do not report it twice. Tap one to open it in the defect book. Where defects have a marked place it is shown with them, and {{t:maintenance.schema.map.open}} shows them on the [damage map](help:maintenance/defects#map).

If something is wrong, tap {{t:operations.defect.report}}. The button is there only once, at the bottom of the screen, and stays there while you scroll. In the dialog choose the {{t:operations.defect.point}} where you noticed it; the item you just marked {{t:operations.result.NOT_OK}} is suggested. With {{t:photos.take}} you record right away what you see; if the aircraft has a schema, you mark the place as well. The defect goes into the [defect book](help:maintenance/defects), and the chosen item counts as not OK. With {{t:operations.defect.noPoint}} you report something that belongs to no item; the checklist then stays as it is.

## Made a mistake? {#reopen}

Operations administrators and flight instructors can reopen a confirmed checklist of today.
