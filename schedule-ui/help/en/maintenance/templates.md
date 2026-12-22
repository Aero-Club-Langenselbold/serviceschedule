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

Every template applies to one kind of equipment ({{t:maintenance.templates.category}}). If it should only apply to certain types, select them. Without a selection it applies to all types of this kind.

Under {{t:maintenance.taskCategories.field}} you assign the template to a [task category](help:maintenance/templates#categories). Tasks created from the template get it too.

## Using templates {#use}

On the board of a visit you create tasks from them with {{t:maintenance.board.importTemplates}}. There the templates are grouped by task category: one tick at the category chooses [all templates of the category](help:maintenance/board#templates) at once.

If you change or delete a template, tasks already created stay as they are. Only the linked documents are always up to date: if you change them in the template, all tasks created from it show that at once.

## Task categories {#categories}

Categories sort tasks and templates by area, for example fuselage, wings or trailer. They are optional: a task or template can have a category, but does not need one.

![Templates grouped by task category](templates.png)

At the top of this page, {{t:maintenance.taskCategories.title}} lists every category with the number of its templates; below, the templates are grouped by category, the ones without category last. The plus next to a category adds a template straight to that category.

Every category has a colour in which its tasks appear on the board. A new category gets the colour used least so far.

With {{t:maintenance.taskCategories.edit}} you add categories, pick another colour with the colour field in front of the name, rename them and use the arrows to put them in the order in which they appear everywhere. Next to each one you see how many tasks and templates use it. While there is no category yet, you can add the first one right away. If you delete a category, these tasks and templates are kept, only without category.
