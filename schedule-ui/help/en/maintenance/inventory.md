---
title: Inventory
summary: Consumables and spare parts with stock, storage location and supplier.
section: maintenance
order: 6
audience: member
modules: INVENTORY
---
![The inventory](inventory.png)

## Finding items {#find}

Switch between consumables and spare parts, search by name or storage location and filter by kind of equipment or type. {{t:maintenance.inventory.shortOnly}} shows what has to be reordered.

Items are kept by number or, where counting is not worth it, by fill level: enough, almost empty, empty.

## Goods receipt {#receipt}

When new goods arrive, tap {{t:maintenance.inventory.receipt}} at the item and enter the quantity delivered, not the new stock. If there are several storage locations, choose where it is stored. For fill levels you choose the level after the delivery.

## Taking material {#consume}

You do not book a withdrawal here but where the material is needed: in the [task](help:maintenance/board#material), at the [defect](help:maintenance/defects#work), in the [logbook](help:maintenance/logbook#create) or with the incident in the [winch book](help:operations/winch#incident). That way it stays clear what it was for.

## History {#history}

The history of an item shows every change with date and person. For withdrawals you see the quantity, for counts and goods receipts the new stock with the difference.

## Adding and editing items {#item}

Maintenance administrators do this with {{t:maintenance.inventory.add}}.

- **What it fits:** Spare parts belong to a kind of equipment (aircraft, vehicle, other equipment) and, if needed, to certain types. Only fitting parts can be entered for an aircraft later. Consumables without a kind of equipment fit everywhere.
- {{t:maintenance.inventory.locations}}: Every storage location has its own stock. Material is taken from the first location that has any.
- {{t:maintenance.inventory.minQuantity}}: Below this stock the item counts as low.
- {{t:maintenance.inventory.masterData}}: supplier, phone, website, article number and price for the next order. All members see these details.
- {{t:maintenance.inventory.photo.title}}: a photo of the item. It shows small in the inventory list and wherever material is chosen (task, defect, logbook, winch book), so the right item is easier to recognise. Tap the small photo in the list to see it large. It is uploaded with {{t:common.save}}.

{{t:maintenance.inventory.duplicate}} copies everything except the stock, which starts at 0; the photo is copied too.

## Compound material {#compound}

Some parts only work together, a nut and its matching bolt for example. Link them in the form of one of the two items, the link applies to both. If parts of different compounds are mixed in the winch book, the application warns you.

The link does not carry over: if A fits B and B fits C, you have to link A and C separately.
