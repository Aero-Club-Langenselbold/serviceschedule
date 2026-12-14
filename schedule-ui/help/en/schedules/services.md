---
title: Setting up services
summary: Which services there are, when they are needed and how many people they take.
section: schedules
order: 4
audience: schedule
modules: SCHEDULE, WINCH
---
![Services with their periods](services.png)

## Creating a service {#create}

Open {{t:nav.service.list}} and tap {{t:nav.service.add}}.

- {{t:service.minimumAge}}: From this age a member is also assigned alone. Younger members are only assigned to dates with at least two people, at most one of them per date and together with somebody of this age.
- {{t:service.addAtImport}}: Members from the [import](help:members/import) get this service automatically if their status belongs on the service plan.

## Settings {#settings}

A service has one or more settings. Each one says:

- in which period of the year it applies (both days included, it repeats every year)
- on which days: Saturdays, Sundays, public holidays
- from when to when and with how many people

A new service plan suggests its dates from these settings. This is how you give different times for summer and winter, for example. If the end lies before the start, the period runs over the turn of the year.

> The list warns you when two settings of a service overlap. Only one of them applies to a day.

Which public holidays count depends on the state chosen in the [settings](help:settings/schedule).
