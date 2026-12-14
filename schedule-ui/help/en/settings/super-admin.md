---
title: Super administrators
summary: The role for running the whole application and the page Platform.
section: settings
order: 3
audience: super
---
## What super administrators may do {#rights}

Super administrators look after the application, not the club. The role grants no rights in the club, for that they still need {{t:users.roleNames.ROLE_ADMIN}} or a single right. Super administrators

- manage the clubs and the other super administrators on the page [{{t:nav.platform}}](/platform)
- see all entries under [Bugs and requests](help:start/requests#super) and set their status
- are notified about new entries
- can reset an [admin access](help:login/admin#lost)

The platform does not show any data of the clubs, such as their members.

You can see whether you hold the role in your user account at the top right and under [My settings](/profile). Others cannot see it, not even on the page {{t:nav.users}}.

> If several clubs use the application, the role does not apply after logging in through Vereinsflieger. So set up an [admin access](help:login/admin#own) and log in with it.

## Managing clubs {#clubs}

![The clubs on the platform](platform.png)

1. Tap {{t:platform.clubs.add}}.
2. Enter the name and the short name. The {{t:platform.clubs.slug}} is suggested and cannot be changed later.
3. Save, then invite the [first administrator](help:settings/super-admin#first-admin).

The new club starts with all modules and the usual defaults, but without members. If {{t:platform.clubs.add}} is greyed out, the reason is shown above it: either further clubs have not been released on the server yet, or you did not log in with your admin access.

> Think twice about the second club: after that the application can no longer be reset to the version from before several clubs were introduced.

{{t:platform.clubs.rename}} changes the name and the short name. With {{t:platform.clubs.disable}} nobody gets into the club any more, its data is kept. {{t:platform.clubs.enable}} reverts this. The last active club cannot be disabled.

## Inviting the first administrator {#first-admin}

1. Tap {{t:platform.clubs.administrator.button}} next to the club and enter the e-mail address.
2. Tap {{t:adminAccess.invitation.create}}.
3. Pass the link on in person. It is shown only once, the application sends no e-mails.

The person sets up their [admin access](help:login/admin) through the link. As long as no administrator has logged in, you can repeat the invitation, also for somebody else. After that the club invites further administrators itself. If you enter your own address, you are an administrator of this club at once.

## Granting the role {#grant}

On the tab {{t:platform.tabs.admins}} you appoint further super administrators by their e-mail address. They need to have an account already.

> First make sure that the account really belongs to this person. Club administrators can add accounts for e-mail addresses of others.

If somebody shows {{t:platform.admins.noAccess}}, they should set one up. Ideally at least two super administrators have an admin access, so that one can help the other.

## Protection of the role {#protection}

Super administrators cannot be deleted, and nobody can impersonate them. {{t:platform.admins.revoke}} takes the role from others, but not from yourself. So there is always at least one super administrator. The role does not apply on the kiosk tablet.

## Log {#log}

The tab {{t:platform.tabs.log}} shows who added, renamed, disabled or enabled a club, invited a first administrator or granted the role, and when. Entries cannot be deleted.
