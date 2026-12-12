---
title: Users, roles and rights
summary: Who has logged in and who may manage what.
section: members
order: 3
audience: admin
---
![Users with their rights](users.png)

## Users and members {#difference}

A user is an account somebody logs in with. A member is listed in the [member list](help:members/list). The two belong together if the e-mail address is the same.

## Granting rights {#permissions}

All changes apply immediately. {{t:users.roleNames.ROLE_ADMIN}} may do everything in the club. For single areas a right is enough:

- {{t:users.permissionNames.PERMISSION_SCHEDULE_MANAGE}}: services, service plans, members and their settings
- {{t:users.permissionNames.PERMISSION_MEMBER_MANAGE}}: member list, import and the roles of the winch training
- {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}}: aircraft, tasks, templates, sign-offs, inventory and winch book
- {{t:users.permissionNames.PERMISSION_OPERATIONS_MANAGE}}: approving checklists, archive, winch book and winch training
- {{t:users.permissionNames.PERMISSION_ALARM_MANAGE}}: event log of the alarm system

You cannot take the administrator role away from yourself.

## Seeing it as somebody else {#impersonate}

{{t:users.impersonate}} shows you the member area the way this user sees it, for example to help with a question. Whatever you enter counts as theirs. {{t:nav.stopImpersonation}} in the header takes you back.

## Admin access {#access}

For other administrators you create a [link](help:login/admin#invitation) here that lets them set up their admin access.

## Trophies {#achievements}

The window shows which trophies a user has and what each one is for. You can grant one by hand or take back one granted by mistake.

## Deleting a user {#delete}

The account is made anonymous and the person can no longer log in. Their entries in checklists, winch book and maintenance keep their name. Administrators and your own account cannot be deleted.

> Accounts without an entry in the member list are deleted automatically every night, except those of administrators.
