---
title: Getting started with a new club
summary: What you set up, step by step, as the administrator of a new club before the members begin.
section: settings
order: 1
audience: admin
---
Your club has been created but is still empty. Go through the sections from top to bottom, the order saves you doing things twice. Skip what your club does not use.

## Secure your access {#access}

1. Open the invitation link you were given. It is valid for 72 hours and works only once.
2. Choose your password and connect an authenticator app. This creates your [admin access](help:login/admin#setup), which always lets you in.
3. Use {{t:users.add.adminTitle}} under [{{t:nav.settings}}](/settings) to make a second person an administrator and give them a [link](help:login/admin#invitation). If one of you loses their phone, the other one can still get into the club.

## Set up the club {#club}

Under [{{t:nav.settings}}](/settings), tab {{t:settings.tabs.club}}:

- Check the name and short name, choose a colour and a logo ([more about this](help:settings/administration#club)).
- Look under {{t:settings.club.modules}} to see which areas your club uses. If one is missing or not needed, contact the people who run the application.

## Decide how members log in {#login}

Decide before the first members arrive:

- **With Vereinsflieger:** members use the account they already have. You need an API key of your club. First set the security question, then [store the key](help:settings/administration#vereinsflieger).
- **Without Vereinsflieger:** every member [registers](help:login/register) once with their personal {{t:participants.registrationKey}}. You find it in the member list and pass it on.

> The security question is mandatory for the login through Vereinsflieger because Vereinsflieger only allows a limited number of requests. If the answer is wrong, the login is refused before a request is sent. That way strangers cannot use up your quota. Choose a question that everybody in the club can answer and nobody outside.

## Services and statuses before the members {#before-import}

The import gives members their services right away. So first create what it needs:

1. Create the [services](help:schedules/services#create), including the one of the winch drivers. A service with the same name as a function in Vereinsflieger is assigned automatically by the import from Vereinsflieger.
2. Check the [member statuses](help:settings/schedule#statuses). The usual ones are there already, with their German names as in Vereinsflieger. Only members whose status belongs on the service plans get services.

## Members and rights {#members}

1. [Import the members](help:members/import) from a CSV file or from Vereinsflieger. Apart from administrators, only people in the member list can log in. The application does not send them a message.
2. [Grant rights](help:members/users#permissions) to everybody who looks after an area. They do not have to be administrators for that. Without Vereinsflieger this is only possible once the person has registered.
3. Tell the members: the address of the application and the answer to the security question or their {{t:participants.registrationKey}}.

## What each area needs {#modules}

### {{t:settings.club.moduleNames.SCHEDULE}} {#schedules}

- [country and state](help:settings/schedule#holidays), otherwise the public holidays are missing
- at least one [setting](help:schedules/services#settings) per service with period, days, time and number of people, otherwise a new plan suggests nobody for it
- the right services for each member and [how often it is their turn](help:members/list#ranges)

Then you can [create the first service plan](help:schedules/create#steps).

### Aircraft and equipment {#equipment}

Maintenance, defect book, logbook, checklists and winch book share them. [Create them once](help:maintenance/overview#create), including the winch.

### {{t:settings.club.moduleNames.MAINTENANCE}} {#maintenance}

Describe recurring work as [templates](help:maintenance/templates#create), sort them into [task areas](help:maintenance/templates#categories) such as fuselage or wings if you like, and plan the first visit in the [workshop schedule](help:maintenance/schedule#plan).

### {{t:settings.club.moduleNames.INVENTORY}} {#inventory}

[Create items](help:maintenance/inventory#item) with storage location, stock and minimum stock. Only then can material be recorded on tasks and defects and in the logbook.

### {{t:settings.club.moduleNames.CHECKLISTS}} {#checklists}

Enter the [items to check](help:operations/checklist-admin#template) at the start and end of operations for each aircraft or device and put up the [QR code](help:operations/checklist-admin#qr). Somebody needs the right {{t:users.permissionNames.PERMISSION_OPERATIONS_MANAGE}} to approve checklists.

For the [flight operations](help:operations/flight-operations) choose the services of the [flight directors and flight instructors](help:operations/operations-settings#roles) under [{{t:nav.settings}}](/settings), tab {{t:settings.tabs.operations}} (flight instructors also approve checklists), and add directions and sectors. Create the services before the import.

### {{t:settings.club.moduleNames.WINCH}} {#winch}

Under [{{t:nav.settings}}](/settings), tab {{t:settings.tabs.winch}}:

- {{t:winch.settings.winchDriverServiceLabel}}: without this choice no winch driver can open the winch book.
- {{t:winch.settings.defectAircraft}}: choose your winch. Only then do its defects and checklists appear in the winch book, and every day is in the logbook.
- Adapt the [ropes](help:operations/winch-settings#ropes), including their launch count.

If you share a tablet, every winch driver sets their [kiosk PIN](help:start/profile#pin).

### {{t:settings.club.moduleNames.ALARM}} {#alarm}

Set the [password of the alarm system](help:settings/administration#common) and enter the same one in the alarm system. Until then no messages arrive.

### {{t:settings.club.moduleNames.EVENTS}} {#events}

1. Go through the [checklist for clubs](help:events/club-checklist): bylaws, invitation, data protection.
2. Choose in the [settings of the events](help:events/settings#voting) which member statuses may vote according to your bylaws, otherwise nobody has the right to vote. Also enter the address of your privacy notice there.
3. Give the right {{t:users.permissionNames.PERMISSION_EVENT_MANAGE}} to everybody who chairs or prepares meetings.
4. Do a [trial run](help:events/club-checklist#trial) without binding resolutions.
5. For camps and parties: adapt the [types of activities](help:events/settings#types). This also works without the points before.

### {{t:settings.club.moduleNames.FLIGHT_PREPARATION}} {#flight-preparation}

1. Store an API key of openAIP in the [settings of the flight preparation](help:operations/flight-preparation-settings#openaip), otherwise the map shows no airspaces.
2. Enter the [aircraft with their deviation tables](help:operations/flight-preparation-settings#aircraft) there. Without them the members enter the values themselves.
3. Read the [privacy page](/flight-preparation/privacy) of the module before the members start.

### Ready to use {#nothing-to-do}

Defect book, logbook, statistics and trophies need no further settings. The defect book comes with three [classifications](help:maintenance/defects#classification) for paint damage, unclear defects and pilot information; adapt them if needed. So that defects can be marked on a drawing, create a [schema](help:maintenance/overview#schema) for every aircraft.

## The essentials of everyday use {#essentials}

- Members [enter their availability](help:schedules/availabilities), then you [generate the plan](help:schedules/generate).
- Damage goes into the [defect book](help:maintenance/defects#report), finished work into the [logbook](help:maintenance/logbook#create).
- You tick off the start and end of operations in the [checklists](help:operations/checklists).
- When members join or leave, [import](help:members/import#compare) again. The comparison shows what has changed and who is missing. Remove those who left one by one.

The question mark at the top opens the matching help on every page. Report errors and suggestions under [{{t:nav.requests}}](/request/list).
