---
title: Service plan administration
summary: Public holidays, minimum numbers and what a member status means for the service plan.
section: settings
order: 3
audience: schedule
modules: SCHEDULE
---
![Settings for the service plans](settings-schedule.png)

## Public holidays {#holidays}

Under {{t:settings.sections.plans}} choose country and state. They decide on which public holidays new service plans suggest [services](help:schedules/services#settings).

## Values for the plans {#values}

- {{t:settings.keys.min_participation_count}}: Every member has to be available on at least this many days, otherwise they cannot save their answers. 0 switches the rule off.
- {{t:settings.keys.default_min_assignments}} and {{t:settings.keys.default_max_assignments}}: A service newly given to a member starts with these values. Nothing changes for existing members, use the [member list](help:members/list#ranges) for them.

## Member status {#statuses}

For every status, spelled as in Vereinsflieger, you set:

- {{t:settings.memberStatuses.addToSchedule}}: Members with this status get their services during the [import](help:members/import).
- {{t:settings.memberStatuses.defaultAvailable}}: This is how dates count that a member does not answer. If it is off, the member counts as not available.

Statuses that only occur with members but are not set up here are marked. Until you set them up, their members get no services during the import.
