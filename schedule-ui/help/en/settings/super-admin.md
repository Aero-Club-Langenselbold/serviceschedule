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

The platform does not show any data of the clubs, such as their members. If you have to help in a club, you can [work as this club](help:settings/super-admin#work-as-club).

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

## Switching modules {#modules}

With {{t:platform.modules.button}} you decide which areas a club uses. Everything else is hidden from its members.

1. Switch the modules on or off and save.
2. If you switch something off, you first see how many members lose which right.
3. Confirm with {{t:platform.modules.switchOff}}.

The data is kept and is there again once you switch the module back on.

> Lost rights do not come back. An administrator of the club has to grant them again.

## Working as a club {#work-as-club}

With {{t:platform.work.button}} you get the rights of an administrator in this club for up to an hour. You see everything there, including the data of the members. Only use it when the club needs your help.

- The bottom of the page always shows which club you are working as. {{t:platform.work.leave}} takes you back to the platform.
- Every access is logged. The administrators of the club see this in their settings.
- What you add during this time may appear in the club without your name if you are not a member there.
- Personal things such as trophies, kiosk PIN and admin access are not available meanwhile.

## Granting the role {#grant}

On the tab {{t:platform.tabs.admins}} you appoint further super administrators by their e-mail address. They need to have an account already.

> First make sure that the account really belongs to this person. Club administrators can add accounts for e-mail addresses of others.

If somebody shows {{t:platform.admins.noAccess}}, they should set one up. Ideally at least two super administrators have an admin access, so that one can help the other.

## Protection of the role {#protection}

Super administrators cannot be deleted, and nobody can impersonate them. {{t:platform.admins.revoke}} takes the role from others, but not from yourself. So there is always at least one super administrator. The role does not apply on the kiosk tablet.

## Log {#log}

The tab {{t:platform.tabs.log}} shows who added, renamed, disabled or enabled a club, changed its modules, worked as a club, invited a first administrator or granted the role, and when. The single accesses while working as a club are only in the [log of the club](help:settings/administration#log). Entries cannot be deleted.
