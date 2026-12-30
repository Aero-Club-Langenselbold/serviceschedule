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

If tasks have a [task area](help:maintenance/templates#categories), the whole card is shown in the colour of the area: a light background, a strong strip on the left and the area as a badge. So you see at a glance what belongs together. With {{t:maintenance.taskCategories.field}} at the top you show only the tasks of one area or the ones {{t:maintenance.taskCategories.without}}.

## Working on a task {#work}

Tap a card to open it.

1. {{t:maintenance.task.start}} shows the others that you are working on it. The first tick in the checklist does the same.
2. Tick off the steps. With the last one the task counts as done.
3. If a task has no checklist, tap {{t:maintenance.task.finish}}. If it has one, this button ticks all remaining steps.
4. Write down anything noticeable under {{t:maintenance.task.notes}}.

Under {{t:maintenance.documents.title}} you find linked instructions. They open in a new tab.

On a computer you can also drag cards to another column. {{t:maintenance.task.history}} shows who did what and when.

## Order {#order}

Some work builds on other work: the seat pan can only be installed once it has been removed. If a card has a lock, the tasks it still waits for are named next to it. Once all of them are done, the lock disappears and you can begin. They do not have to be signed off for that.

In the task you find this work under {{t:maintenance.task.prerequisites}}. Tap one to open it. While the task is locked, you cannot start it, tick steps or report it as done, but you can add notes and material.

> If a task that was already done is reopened, the tasks after it are locked again, even if they have been started or finished. Setting them back is always possible.

Maintenance administrators set the order when [creating or editing](help:maintenance/board#create) a task. If they delete a task, no other one waits for it any more.

## Material used {#material}

Enter under {{t:maintenance.material.title}} what you took from the inventory. Counted items are deducted, fill levels are only noted. If you made a mistake, change the quantity or remove the line, and it is booked back.

## Signing off {#sign}

Maintenance administrators check finished tasks and confirm them with {{t:maintenance.task.sign}}. After that the task is locked until the sign-off is withdrawn.

## Creating a task {#create}

Maintenance administrators create tasks on the chosen board. The checklist has one step per line. Under {{t:maintenance.documents.title}} you link instructions, in addition to the ones of the template. {{t:maintenance.task.defect}} links the task to a defect of the same aircraft or equipment. Under {{t:maintenance.taskCategories.field}} you assign it to a task area if you like.

If something else has to be finished before, choose these tasks under {{t:maintenance.task.prerequisites}}. You can choose from the tasks of the same board, so create the earlier work first. The task area is shown in front of the title. Tasks that wait for this one themselves are missing in the list. Tasks from templates already bring their [order](help:maintenance/templates#order) along, you can still change it here.

{{t:maintenance.task.duplicate}} creates a copy without ticks, notes and material, with the same task area and the same order.

## Creating from templates {#templates}

{{t:maintenance.board.importTemplates}} shows all [templates](help:maintenance/templates) that fit the aircraft or equipment. Choose the work to be done during this visit. Templates that are already on the board are not added twice.

The templates are grouped by task area. The tick at an area chooses all of its templates at once, so the aircraft or equipment gets, for example, all work on the fuselage. You can deselect single templates afterwards. The new tasks take over the task area and the [order](help:maintenance/templates#order) of their template.
