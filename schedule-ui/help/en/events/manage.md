---
title: Managing events
summary: Creating and starting events, joining and attendance, ending them and the details for the minutes.
section: events
order: 2
audience: events
modules: EVENTS
---
## Creating {#create}

Create an event under [{{t:nav.events}}](/events) with {{t:events.add}}. Only title and start are needed. At first it is a draft that only event administrators see.

- {{t:events.form.description}}: room for the agenda. Other members only see name, time and place.
- {{t:events.form.joinMode}}: with {{t:events.joinMode.CODE}} participants need the code shown on site. Choose {{t:events.joinMode.LIST}} for online meetings.
- {{t:events.form.quorum}}: a number or a share of the votes. The application works out from the member list how many that are and rounds up. It only shows the number and blocks nothing.

> In Germany, people who are not on site may only take part if the invitation or your bylaws provide for it (§ 32 (2) BGB).

## Steps {#steps}

1. {{t:events.steps.publish.button}}: every member sees name, time and place. You can still change the event.
2. {{t:events.steps.start.button}}: only tap it when the event begins. The time is recorded, and members can join from now on.
3. {{t:events.steps.end.button}}: nothing can be changed afterwards.

No step can be undone.

## Join code {#code}

{{t:events.code.show}} fills the screen with the QR code, for example for a projector. For an invitation you can copy the link or download the QR code. It only works once the event is running.

If the code got into the wrong hands, tap {{t:events.code.renew}}. The old one stops working at once. Whoever has joined already stays.

## Attendance {#attendance}

While the event is running you see who is there, how many votes are present and whether that is enough for the quorum. The list updates by itself. Only event administrators see it.

- **Without a smartphone or an account:** search for the member under {{t:events.attendance.enterTitle}} and tap {{t:events.attendance.enter}}. They then vote outside of the application.
- **Left early:** tap {{t:events.attendance.left}}. The member stays on the list but no longer counts as present. {{t:events.attendance.back}} undoes it.
- **Right to vote:** it is recorded when a member joins. If you corrected the member list or the [settings](help:events/settings#voting) afterwards, tap {{t:events.attendance.recheck}}.

### Vote of the youth {#youth}

If the youth of your club votes together, choose here who casts its vote. This can be any member, also a grown-up with a vote of their own. The vote only counts as present while this person is there.

> Members can only join for themselves. While you work as another user, joining is blocked.

## Details for the minutes {#minutes}

Enter chairperson, minute taker, invitation and other proceedings before you end the event. What you have not saved yet is saved when you end it.

> Resolutions are only valid if their subject was part of the invitation. Publishing the event here only replaces the invitation if your bylaws allow it.

## Deleting {#delete}

You can delete drafts, planned and ended events. A running one has to be ended first. Deleted events cannot be restored.
