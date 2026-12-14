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

## Filling it in {#fill}

1. Tap {{t:operations.today.start}} if nobody has done so yet.
2. Answer every item with {{t:operations.result.OK}} or {{t:operations.result.NOT_OK}}. Add a remark if needed.
3. Once all items are checked, tap {{t:operations.checklist.submit}}.

Several people can help at the same time. Every item shows who checked it. Depending on the checklist, an operations administrator then approves it.

Only the checklist of today can be filled in. Every day there is one for {{t:operations.kind.START}} and one for {{t:operations.kind.END}} per piece of equipment, if they were set up.

## A defect during the check {#defect}

If something is wrong, tap {{t:operations.defect.report}} at the item. The defect goes into the [defect book](help:maintenance/defects), and the item counts as not OK.

## Made a mistake? {#reopen}

An operations administrator can reopen a confirmed checklist of today.
