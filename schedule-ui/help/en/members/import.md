---
title: Importing members
summary: Take over the member list from a CSV file or from Vereinsflieger.
section: members
order: 2
audience: members
---
## Choosing the source {#source}

- **{{t:participants.vf.csvTitle}}:** Choose the file and tap {{t:participants.import}}.
- **{{t:participants.vf.title}}:** Only available if an API key is stored. {{t:participants.vf.submitSession}} uses your current login. The Vereinsflieger account needs the right to edit member data there. If yours does not have it, use {{t:participants.vf.useCredentials}}.

Nothing is saved yet: you first see a comparison.

## Checking the comparison {#compare}

Members are matched by their e-mail address. The list shows new members, changed ones and those missing in the import. For changes the old value is crossed out next to the new one.

Functions from Vereinsflieger are matched with the service of the same name. The matches are shown above the list. Only members whose [status](help:settings/schedule#statuses) belongs on the service plan get services.

Vereinsflieger also provides {{t:participants.mobileNumber}} and {{t:participants.phoneNumber}}, the private number before the business one. If a number is missing there, the stored one is kept. The CSV file contains no numbers.

## Accepting {#accept}

Accept single rows or all new and changed ones at once with {{t:participants.acceptAll.title}}.

Every accepted member also becomes a [user](help:members/users) if they are not one yet. Members without changes who only lack the user are included in {{t:participants.acceptAll.title}}. Nobody gets a message or special rights because of it.

> Accepting replaces the services of a member with those of the import, even if you had changed them by hand. The number per service is kept for services the member already had.

Members missing in the import are never deleted together. Remove them one by one if needed.

## Members not imported {#skipped}

Nobody can be imported without an e-mail address or a date of birth. Members who have left are skipped. You can still select them in the list of members not imported and take them over.
