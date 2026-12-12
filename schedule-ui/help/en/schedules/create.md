---
title: Creating a service plan
summary: From an empty plan to fixed dates the members can answer.
section: schedules
order: 5
audience: schedule
---
> Only administrators see the management buttons on the page with the service plans. Members with the right {{t:users.permissionNames.PERMISSION_SCHEDULE_MANAGE}} see the buttons for members there.

## Steps {#steps}

1. Create the plan
2. Set the dates, after that the plan is open
3. The members enter their availability
4. [Check the availability](help:schedules/matrix)
5. [Generate the plan](help:schedules/generate), which publishes it

## Creating the plan {#create}

Tap {{t:nav.plan.add}} and enter name, description and period. The period cannot be changed later.

## Setting the dates {#details}

![Dates of a plan](plan-details.png)

{{t:plan.actionLabels.details}} opens the dates. For a new plan they are suggested from the [settings of the services](help:schedules/services#settings).

- Adjust number and times per day and service. The number 0 means that the service does not take place that day.
- {{t:plan.addDate}} adds another day, the bin removes one.
- A {{t:plan.dayComment.label}} (a club event, for example) appears in the finished plan and in the PDF, and the day is highlighted.

Tap {{t:plan.save}}. From now on the members can enter their availability. Once the plan is published, the dates can no longer be changed, but comments can.
