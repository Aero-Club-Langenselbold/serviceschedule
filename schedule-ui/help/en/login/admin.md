---
title: Admin access
summary: Login for administrators with their own password and an authenticator app, independent of Vereinsflieger.
section: login
order: 4
audience: admin
public: true
---
## What is it for? {#purpose}

The admin access also works when Vereinsflieger cannot be reached or the stored API key is no longer valid. Set it up before you need it. It is open to administrators and super administrators.

## Setting it up yourself {#own}

1. Log in as usual and open {{t:nav.profile}} (user account at the top right).
2. Tap {{t:adminAccess.setup}} at {{t:adminAccess.title}}.
3. Choose a password with at least 12 characters.
4. Scan the QR code with an authenticator app and enter the code the app shows.
5. Tap {{t:adminAccess.save}}.

Use {{t:adminAccess.change}} to replace the password or the app later. You need the current password and a current code for that.

## Logging in {#login}

At the bottom of the login window, {{t:login.admin.link}} leads to the admin login. Enter your e-mail address, password and the code from the app. Every code works only once. After five failed attempts the login is locked for 15 minutes.

If several clubs use the application, first choose the club you administer. {{t:login.admin.platform}} is for super administrators who do not want to open a club.

## A link for other administrators {#invitation}

On the page {{t:nav.users}} you create a link for another administrator with {{t:adminAccess.invitation.button}}:

1. Tap {{t:adminAccess.invitation.create}}.
2. Copy the link and pass it on personally in a secure way. It is shown only this once, the application does not send e-mails.

Super administrators create links for other super administrators on the [platform](help:settings/super-admin#grant).

The link is valid for 72 hours and works once. Links created by administrators only set up a new access. Only the link of a super administrator can reset an existing one. Anyone who belongs to several clubs also needs the link of a super administrator.

> Whoever opens the link can set up the access. Do not post it in a group.

## Using a link {#setup}

Open the link, choose your password, scan the QR code and enter the code from the app. {{t:login.setup.submit}} logs you in right away. If the page says the link is invalid, ask for a new one.

If you already have an admin access in another club, you keep your password and app. Tap {{t:login.setup.toLogin}} and log in with them. Only then does your access open this club as well.

## Lost your password or app {#lost}

A super administrator can reset your access with a link. As long as the normal login works, you can also get in that way.
