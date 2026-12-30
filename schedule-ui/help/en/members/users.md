---
title: Users, roles and rights
summary: Who may use the application and who manages what.
section: members
order: 3
audience: admin
---
![Users with their rights](users.png)

## Users and members {#difference}

A user is an account somebody logs in with. A member is listed in the [member list](help:members/list). The two belong together if the e-mail address is the same.

With the [import](help:members/import#accept) every member automatically gets a user. {{t:users.pending}} means that they have never used the application. They log in through Vereinsflieger or [register](help:login/register) with their key.

## Adding a user {#add}

{{t:users.add.title}} adds somebody before they log in for the first time:

- **Member:** the e-mail address has to be in the member list.
- **Administrator:** choose {{t:users.add.asAdmin}}. They do not have to be in the member list. Create a [link](help:login/admin#invitation) for their admin access afterwards.

## Granting rights {#permissions}

All changes apply immediately. {{t:users.roleNames.ROLE_ADMIN}} may do everything in the club. For single areas a right is enough:

- {{t:users.permissionNames.PERMISSION_SCHEDULE_MANAGE}}: services, service plans, members and their settings
- {{t:users.permissionNames.PERMISSION_MEMBER_MANAGE}}: member list, import and the roles of the winch training
- {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}}: aircraft, tasks, templates, sign-offs, inventory and winch book
- {{t:users.permissionNames.PERMISSION_OPERATIONS_MANAGE}}: approving checklists, archive, winch book and winch training
- {{t:users.permissionNames.PERMISSION_EVENT_MANAGE}}: the events of the club and their settings
- {{t:users.permissionNames.PERMISSION_FLIGHT_PREPARATION_MANAGE}}: addresses and keys of the flight preparation
- {{t:users.permissionNames.PERMISSION_ALARM_MANAGE}}: event log of the alarm system

You cannot take the administrator role away from yourself.

> Without Vereinsflieger you can only grant rights once the member has registered.

## Seeing it as somebody else {#impersonate}

{{t:users.impersonate}} shows you the application the way this user sees it, for example to help with a question. Whatever you enter counts as theirs. Under {{t:nav.profile}} you can also switch their [messages by WhatsApp](help:start/profile#whatsapp) on or off; this applies to all their clubs. {{t:nav.stopImpersonation}} in the header takes you back.

## Admin access {#access}

For other administrators you create a [link](help:login/admin#invitation) here that lets them set up their admin access.

## Trophies {#achievements}

The window shows which trophies a user has and what each one is for. You can grant one by hand or take back one granted by mistake.

## Deleting a user {#delete}

They no longer belong to the club and cannot log in here any more. Their account is made anonymous if they do not need it anywhere else in the application. Their entries in checklists, winch book and maintenance keep their name. Administrators and your own account cannot be deleted.

> Users without an entry in the member list are deleted automatically every night, except those of administrators.
