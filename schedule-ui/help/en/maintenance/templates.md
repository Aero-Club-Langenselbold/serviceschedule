---
title: Task templates
summary: Describe recurring work once and use it for every visit.
section: maintenance
order: 8
audience: maintenance
modules: MAINTENANCE
---
## Creating a template {#create}

Tap {{t:maintenance.templates.add}} and describe the work like a [task](help:maintenance/board#create): title, description, who it is suitable for, estimated duration and checklist.

Under {{t:maintenance.documents.title}} you link instructions, for example the maintenance manual. {{t:maintenance.documents.add}} adds further ones. The documents themselves are not uploaded: make sure that everybody working on it may open them.

Every template applies to one kind of equipment ({{t:maintenance.templates.category}}): aircraft, vehicle or other equipment. If it should only apply to certain types, select them. Without a selection it applies to all types of this kind.

Under {{t:maintenance.taskCategories.field}} you assign the template to a [task area](help:maintenance/templates#categories) such as fuselage or wings. Tasks created from the template get it too.

## Using templates {#use}

On the board of a visit you create tasks from them with {{t:maintenance.board.importTemplates}}. There the templates are grouped by task area: one tick at the area chooses [all templates of the area](help:maintenance/board#templates) at once.

If you change or delete a template, tasks already created stay as they are. Only the linked documents are always up to date: if you change them in the template, all tasks created from it show that at once.

## Order {#order}

If work builds on other work, choose in the later template under {{t:maintenance.task.prerequisites}} the templates that come first. You can choose from the templates of the same kind of equipment, without the ones that wait for this one themselves. The task area is shown in front of the title. When you create tasks from them, they [wait for each other](help:maintenance/board#order).

- If work in between is missing on the board, the order of the rest still applies.
- If earlier work is added to the board later, only tasks that are still open wait for it.
- If you change the order in the template, tasks already created keep theirs.

## Task areas {#categories}

Task areas sort tasks and templates by the part that is worked on, for example fuselage, wings or trailer. They are something else than the kind of equipment a template applies to. They are optional: a task or template can have a task area, but does not need one.

![Templates grouped by task area](templates.png)

At the top of this page, {{t:maintenance.taskCategories.title}} lists every task area with the number of its templates; below, the templates are grouped by area, the ones without area last. The plus next to an area adds a template straight to that area.

Every task area has a colour in which its tasks appear on the board. A new area gets the colour used least so far.

With {{t:maintenance.taskCategories.edit}} you add task areas, pick another colour with the colour field in front of the name, rename them and use the arrows to put them in the order in which they appear everywhere. Next to each one you see how many tasks and templates use it. While there is no task area yet, you can add the first one right away. If you delete an area, these tasks and templates are kept, only without task area.
