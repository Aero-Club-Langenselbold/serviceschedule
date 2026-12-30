---
title: Club
summary: Name, colour and logo, login through Vereinsflieger, WhatsApp, administrators and alarm system.
section: settings
order: 2
audience: admin
---
Are you just setting up your club? [Getting started with a new club](help:settings/getting-started) takes you through everything step by step.

The tab {{t:settings.tabs.club}} is divided into sections, on the left on a computer, above the content on a phone. Changing the section keeps what you have not saved yet. Changing the tab loses it.

![The settings of the club](settings-club.png)

## Name, colour and logo {#club}

This is how members see your club, already on the login page:

- {{t:settings.club.name}} and {{t:settings.club.shortName}}: the name is also in the PDF of the service plans and in the calendar of one's own services. The short name is used where there is little space.
- {{t:settings.club.color}}: colours buttons, links and highlights. You choose from colours that keep text easy to read.
- {{t:settings.club.logo}}: at the top left. A wide picture with a transparent background fits best. As PNG or JPEG it is also in the PDF of the service plans, otherwise only the name is there.
- {{t:settings.club.favicon}}: in the tab of the browser. Use a simple, square picture.

Name and colour apply after {{t:settings.save}}, pictures as soon as you choose them. {{t:settings.club.removePicture}} brings back the delivered picture.

{{t:settings.club.modules}} shows which areas your club uses. Everything else is hidden. Only the super administrators, who run the application, can change that.

## Login through Vereinsflieger {#vereinsflieger}

As soon as an API key is stored, all members log in with their Vereinsflieger account. Without a key, local passwords apply.

1. First set up your [admin access](help:login/admin#own). It always lets you in, even if something goes wrong with Vereinsflieger.
2. Set the security question and its answer and tell the club members both. It is mandatory because Vereinsflieger only allows a limited number of requests: after a wrong answer no request is sent, and strangers cannot try out passwords.
3. Enter the API key and your own Vereinsflieger login details for a test login. The e-mail address there has to be your user name here.
4. Tap {{t:settings.vf.save}}. The key is only saved if the test succeeds.

The key is stored encrypted and never shown again.

> Important: only members in the [member list](help:members/list) get in. Import them from a CSV file before, or from Vereinsflieger right after.

## Removing the key {#remove}

After {{t:settings.vf.remove}} local passwords apply again. Members who have only logged in through Vereinsflieger have none and cannot get in for the time being. Administrators use their admin access.

## Messages by WhatsApp {#whatsapp}

If a gateway is stored here, members also get the [notifications](help:start/notifications) of the bell by WhatsApp, with a link to the entry. The ones about meetings and the reminders to event administrators are only shown in the bell. The message goes to the {{t:participants.mobileNumber}} in the [member list](help:members/list#phone). Whoever has none, or switched WhatsApp off in [their settings](help:start/profile#whatsapp), gets no message.

1. You need a WhatsApp gateway with the interface of wwebjs-api that is connected to a WhatsApp account of the club.
2. Enter the complete address for sending under {{t:settings.whatsapp.url}} and the {{t:settings.whatsapp.apiKey}} of the gateway. The server of the application has to reach the address, not your browser.
3. Check {{t:settings.whatsapp.appUrl}}. The links start with it, so it has to work from a phone too. They can only be tapped if the address has a domain, not with `localhost` or an IP address. If the phone does not know the sender yet, links often only work once the member saves it as a contact or replies.
4. Tap {{t:settings.save}}. No test message is sent. If nothing arrives, the reason is in the log of the server.

The key is stored encrypted and never shown again. You enter it anew with every change. {{t:settings.whatsapp.remove}} stops the messages.

> Name, content of the notification and mobile number go to WhatsApp. Clarify in the club beforehand that the members agree.

## Administrators {#admins}

Here you find all administrators of the club. For everybody else you create a [link](help:login/admin#invitation) that lets them set up their admin access. Your own one is in the [personal settings](help:start/profile).

{{t:users.add.adminTitle}} makes somebody a new administrator. They do not have to be in the member list. Send them the link afterwards.

> Make sure that at least two administrators have set up their access.

## Alarm system {#common}

The alarm system uses this password to send its messages. Only change it together with the alarm system.

## Data export {#export}

{{t:settings.clubExport.button}} gives you all data of your club as a ZIP file: a JSON file per area, plus photos, logo and favicon. Data of modules that are switched off is included too. The enclosed `README.txt` explains the files.

Passwords and other credentials, notifications and the entries of the bug list are not included.

If your club is to be disabled or deleted, export the data first. Afterwards nobody gets in any more.

> The file contains personal data of all members. Keep it safe and delete it when you no longer need it.

## Log {#log}

Super administrators normally see no data of your club. To help, however, they can work as your club for up to an hour. {{t:settings.clubLog.title}} shows when that was, who it was and which modules were changed. Switch on {{t:settings.clubLog.requests}} to see every access during that time.

If somebody loses a right because a module was switched off, that is listed here too.
