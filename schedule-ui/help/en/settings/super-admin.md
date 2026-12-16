---
title: Super administrators
summary: The role for running the whole application and the page Platform.
section: settings
order: 4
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
3. Switch on the modules the club uses. None is on at first, and it has to be at least one. You can change this later under [Modules](help:settings/super-admin#modules).
4. Save, then invite the [first administrator](help:settings/super-admin#first-admin).

The new club starts with the chosen modules and the usual defaults, but without members. If {{t:platform.clubs.add}} is greyed out, you did not log in with your [admin access](help:login/admin).

{{t:platform.clubs.rename}} changes the name and the short name. With {{t:platform.clubs.disable}} nobody gets into the club any more, its data is kept. {{t:platform.clubs.enable}} reverts this. The last active club cannot be disabled.

## Deleting a club {#delete}

You can only delete a disabled club, and only if you logged in with your [admin access](help:login/admin).

1. Ask the club whether it still needs its data. Its administrators can only [export](help:settings/administration#export) it while the club is not disabled.
2. Disable the club with {{t:platform.clubs.disable}}.
3. Tap {{t:platform.deletion.button}} and enter the name of the club to confirm.
4. Tap {{t:platform.deletion.plan}}. From now on the list shows when the club will be deleted.

Until then nobody gets in. {{t:platform.deletion.cancel}} reverts it, the club is disabled again then. After that all of its data disappears. Accounts that belong to no other club are made unrecognisable. Only entries of the bug list stay.

> Once the period is over there is no way back.

## Inviting the first administrator {#first-admin}

1. Tap {{t:platform.clubs.administrator.button}} next to the club and enter the e-mail address.
2. Tap {{t:adminAccess.invitation.create}}.
3. Pass the link on in person. It is shown only once, the application sends no e-mails.

The person sets up their [admin access](help:login/admin) through the link. What to do next is described for them in [Getting started with a new club](help:settings/getting-started). As long as no administrator has logged in, you can repeat the invitation, also for somebody else. After that the club invites further administrators itself. If you enter your own address, you are an administrator of this club at once.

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

If somebody shows {{t:platform.admins.noAccess}}, create a [one-time link](help:login/admin#invitation) with {{t:adminAccess.invitation.button}} and pass it on to them. With it they choose their password and set up the authenticator app themselves, even if they have only logged in through Vereinsflieger so far. If somebody has lost their password or app, such a link resets the access. You cannot create one for yourself.

Ideally at least two super administrators have an admin access, so that one can help the other.

## Protection of the role {#protection}

Super administrators cannot be deleted, and nobody can impersonate them. {{t:platform.admins.revoke}} takes the role from others, but not from yourself. So there is always at least one super administrator. The role does not apply on the kiosk tablet.

## Log {#log}

The tab {{t:platform.tabs.log}} shows who added, renamed, disabled or enabled a club, changed its modules, planned its deletion or took it back, worked as a club, invited a first administrator or granted the role, and when. The single accesses while working as a club are only in the [log of the club](help:settings/administration#log). Entries cannot be deleted. When a club is deleted, only what they tell about its members disappears.
