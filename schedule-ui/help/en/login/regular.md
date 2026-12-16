---
title: Logging in
summary: How to get into the application, with Vereinsflieger or with a password of your own.
section: login
order: 1
audience: member
public: true
---
![The login window](login.png)

## Which login does my club use? {#which}

The club decides how its members log in. The login window tells you: if there is a security question below the password, you log in with your Vereinsflieger account. Otherwise you use the password you chose when you registered.

If you opened a certain page before logging in, for example through a link or a QR code, you get there after logging in, otherwise to the home page.

## Logging in with Vereinsflieger {#vereinsflieger}

1. Choose {{t:login.modes.regular}} at the top.
2. Enter the login details of your Vereinsflieger account under {{t:login.username}} and {{t:login.password}}.
3. Answer the club's security question. Upper and lower case do not matter. Ask in the club if you do not know the answer.
4. If your Vereinsflieger account uses two-factor authentication, also enter the current code: {{t:login.authSecret}}. Otherwise leave the field empty.
5. Tap {{t:login.submit}}.

> Your password is only passed on to Vereinsflieger to log you in and is not stored here. You can only change or reset it at Vereinsflieger.

## Logging in with your own password {#local}

Without Vereinsflieger you log in with your e-mail address and your password. The first time, you have to [register](help:login/register).

## When several clubs use the application {#clubs}

If only your club uses the application, you are never asked for the club. Otherwise:

- **With your own password:** Log in as described. If you are a member of several clubs, you choose the club afterwards. The device remembers your choice and opens this club right away the next time.
- **With Vereinsflieger:** Tap {{t:login.club.withVereinsflieger}} and choose the club first. Its security question only appears after that. {{t:login.club.withPassword}} takes you back.

How to change later is described under [Changing the club](help:start/profile#club).

## If it does not work {#problems}

- **{{t:error.credentials}}:** The user name, password, answer or code is wrong. A code is only valid for a short time, so wait for the next one if in doubt.
- **Not linked to a club member:** Your e-mail address at Vereinsflieger is not in the club's member list. Contact the administrators.
- **Login not completely set up:** Only the administrators can fix this. They get in through the [admin login](help:login/admin).

On the club's shared tablet the [kiosk login](help:login/kiosk) is quicker.
