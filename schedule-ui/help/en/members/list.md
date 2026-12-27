---
title: Member list
summary: Add and edit members, assign services and set the number of services.
section: members
order: 1
audience: members
---
![The member list](members.png)

## Searching and filtering {#filter}

At the top you search by name or e-mail address. {{t:participants.hideStatus}} hides members with certain statuses, supporting members for example. Your browser remembers the choice.

## Adding and editing a member {#add}

{{t:nav.members.add}} opens the form. Existing members are edited directly in the list. The e-mail address links the member to their user account, so it has to match the one they log in with.

If the club logs in without Vereinsflieger, the list shows the {{t:participants.registrationKey}} the member needs to [register](help:login/register).

## Phone numbers {#phone}

{{t:participants.mobileNumber}} and {{t:participants.phoneNumber}} come from Vereinsflieger or are entered by hand. Only member and schedule administrators see them. If the club has [set up WhatsApp](help:settings/administration#whatsapp), notifications go to the mobile number. Numbers without country code count as German ones and have to start with 0, others with + and the country code.

## Who is on the service plan? {#schedule}

Every member with at least one service. If they do not answer a date, the default answer of their status applies ([settings](help:settings/schedule#statuses)). You can override it for single members.

## Number of services {#ranges}

For each service you set how often a member is on duty per plan, at least and at most.

- An empty maximum means unlimited.
- {{t:participants.range.onlyOnRequest}}: The member is never assigned automatically, only on dates they asked for this service.
- {{t:participants.range.bulk.open}} sets the values of a service for all members who have it. Values set individually are lost.

Newly assigned services start with the values from the [settings](help:settings/schedule#values).

## Deleting {#delete}

The member's availability answers are deleted. Their name stays in existing plans.
