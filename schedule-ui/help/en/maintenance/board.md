---
title: Board and tasks
summary: Take on, tick off and sign off the work of a workshop visit.
section: maintenance
order: 2
audience: member
modules: MAINTENANCE
---
![The board of a workshop visit](board.png)

## Choosing the board {#visit}

Every workshop visit has its own board. Choose the visit at the top. {{t:maintenance.board.unscheduled}} collects work done on the side. The columns show whether a task is open, in progress or done.

## Working on a task {#work}

Tap a card to open it.

1. {{t:maintenance.task.start}} shows the others that you are working on it. The first tick in the checklist does the same.
2. Tick off the steps. With the last one the task counts as done.
3. If a task has no checklist, tap {{t:maintenance.task.finish}}. If it has one, this button ticks all remaining steps.
4. Write down anything noticeable under {{t:maintenance.task.notes}}.

Under {{t:maintenance.documents.title}} you find linked instructions. They open in a new tab.

On a computer you can also drag cards to another column. {{t:maintenance.task.history}} shows who did what and when.

## Material used {#material}

Enter under {{t:maintenance.material.title}} what you took from the inventory. Counted items are deducted, fill levels are only noted. If you made a mistake, change the quantity or remove the line, and it is booked back.

## Signing off {#sign}

Maintenance administrators check finished tasks and confirm them with {{t:maintenance.task.sign}}. After that the task is locked until the sign-off is withdrawn.

## Creating a task {#create}

Maintenance administrators create tasks on the chosen board. The checklist has one step per line. Under {{t:maintenance.documents.title}} you link instructions, in addition to the ones of the template. {{t:maintenance.task.defect}} links the task to a defect of the same aircraft or equipment. {{t:maintenance.task.duplicate}} creates a copy without ticks, notes and material.

## Creating from templates {#templates}

{{t:maintenance.board.importTemplates}} shows all [templates](help:maintenance/templates) that fit the aircraft or equipment. Choose the work to be done during this visit. Templates that are already on the board are not added twice.
