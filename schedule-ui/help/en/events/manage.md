---
title: Managing events
summary: Creating and starting events, joining, attendance and votes, ending them and the details for the minutes.
section: events
order: 3
audience: events
modules: EVENTS
---
![A running event being managed](event-manage.png)

## Creating {#create}

Create an event under [{{t:nav.events}}](/events) with {{t:events.add}} and choose {{t:events.kind.MEETING}}. For camps or parties there are [activities](help:events/activities#create). Only title and start are needed. As soon as you save it, it is planned: every member sees title, time and place, and whoever has signed in before gets a [notification](help:start/notifications). You can still change it.

- {{t:events.form.description}}: room for the agenda. Other members only see name, time and place.
- {{t:events.form.joinMode}}: with {{t:events.joinMode.CODE}} participants need the code shown on site. Choose {{t:events.joinMode.LIST}} for online meetings.
- {{t:events.form.quorum}}: a number or a share of the votes. The application works out from the member list how many that are and rounds up. It only shows the number and blocks nothing.

> In Germany, people who are not on site may only take part if the invitation or your bylaws provide for it (§ 32 (2) BGB).

## Steps {#steps}

1. {{t:events.steps.start.button}}: only tap it when the event begins. The time is recorded, and members can join from now on.
2. {{t:events.steps.end.button}}: open votes are closed, and nothing can be changed afterwards. If votes from the room are missing, enter them first.

No step can be undone.

## Join code {#code}

{{t:events.code.show}} fills the screen with the QR code, for example for a projector. For an invitation you can copy the link or download the QR code. It only works once the event is running.

If the code got into the wrong hands, tap {{t:events.code.renew}}. The old one stops working at once. Whoever has joined already stays.

## Attendance {#attendance}

While the event is running you see who is there, how many votes are present and whether that is enough for the quorum. The list updates by itself. Only event administrators see it.

- **Without a smartphone or an account:** search for the member under {{t:events.attendance.enterTitle}} and tap {{t:events.attendance.enter}}. They then vote outside of the application.
- **Left early:** tap {{t:events.attendance.left}}. The member stays on the list but no longer counts as present. {{t:events.attendance.back}} undoes it.
- **Entered by mistake:** the bin removes the person completely. This only works while they never joined themselves and no vote was opened yet. After that, only {{t:events.attendance.left}} is possible.
- **Right to vote:** it is recorded when a member joins. If you corrected the member list or the [settings](help:events/settings#voting) afterwards, tap {{t:events.attendance.recheck}}. This is not possible while a vote is open.

### Vote of the youth {#youth}

If the youth of your club votes together, choose here who casts its vote. This can be any member, also a grown-up with a vote of their own. The vote only counts as present while this person is there. You can only change them while no vote is open.

> Members can only join for themselves. While you work as another user, joining is blocked.

## Motions {#motions}

{{t:events.motions.add}} adds the motions the meeting decides on, ideally before the event. Participants see them on the page of the event, numbered in the order you add them.

- {{t:events.motions.form.movers}}: choose members from the member list or type a name such as “Board”. There may be several.
- {{t:events.motions.form.url}}: where the motion can be read, for example in your cloud folder. It opens in a new tab.
- {{t:events.motions.form.file}}: a PDF, a text or Word document or a picture up to 10 MB. Participants download the file.

In a vote you choose the motion it decides on under {{t:events.motions.poll.label}}. As soon as you open such a vote, the motion stays as it is: it can no longer be changed or deleted. The minutes list the motions with all details and name for every vote the motion it decided on.

## Votes {#polls}

### Preparing {#poll-create}

{{t:events.polls.add}} creates a draft, also before the event. Only event administrators see it. The arrows put drafts into the order of the agenda.

- {{t:events.polls.form.type}}: with {{t:events.polls.type.PUBLIC}} the participants see who voted how after closing. With {{t:events.polls.type.ANONYMOUS}} nobody does, not even you.
- {{t:events.polls.form.answers}}: yes, no and abstention or up to 20 of your own, for example for elections. Then you also set how many everybody may tick.
- {{t:events.polls.form.limit}}: when it is over, the vote closes by itself.

### Opening and closing {#poll-run}

Tap {{t:events.polls.open.button}} once the event is running. Whoever may vote in the application gets a notification. From then on question and answers cannot be changed. You see how many have voted, but not how it is going. {{t:events.polls.extend.button}} gives more time. {{t:events.polls.close.button}} is final.

The application only counts. Whether a motion is carried is decided by whoever chairs the meeting: your bylaws say which majority is needed.

### Votes from the room {#poll-external}

Whoever you entered by hand votes by show of hands or on paper. After closing, use {{t:events.polls.external.enter}} to state how many votes each answer got. Only then does everybody see the result, including you. If none of them voted, enter 0.

Miscounted? {{t:events.polls.external.correct}} lets you correct the numbers until the event ends. The result then says that it was corrected.

> If one of them joins by themselves while a vote is open, they still cast this one in the room and only use the application from the next one on.

### Who may not vote {#poll-exclusions}

Whom a decision concerns may not vote on it, for example on a contract with the club (§ 34 BGB in Germany). Choose the person on the draft with {{t:events.polls.exclusions.button}} before you open it. In elections, candidates may vote as well.

## Details for the minutes {#minutes}

Enter chairperson, minute taker, invitation and other proceedings before you end the event. What you have not saved yet is saved when you end it.

> Resolutions are only valid if their subject was part of the invitation. Creating the event here only replaces the invitation if your bylaws allow it.

## Minutes {#protocol}

1. End the event. While it is running there are only preliminary minutes without signatures.
2. Choose the language and tap {{t:events.protocol.download}}. The PDF contains date, attendance, motions, votes and your [details](help:events/manage#minutes), for public votes also the names.
3. Print it. Below every vote a line is left empty: there the chairperson declares whether the motion is carried or who was elected. The application does not decide that.
4. Have it signed as your bylaws require and keep it outside of the application.

> The minutes contain names and, for public votes, who voted how. Only pass them on to people who need them.

## Deleting {#delete}

{{t:events.protocol.title}} tells when the event is deleted automatically. You choose how long events are kept in the [settings](help:events/settings#data).

- **Ended:** it is only deleted once the final minutes have been downloaded. If you need none, tap {{t:events.protocol.waive}}.
- **Planned:** the time counts from the date or the last change, whichever is later.
- **Still running:** it is never deleted automatically. End it once it is over.

The [bell](help:start/notifications) reminds all event administrators and administrators 14 days before the deletion. If the minutes are still missing or nobody ended the event, it reminds them again every 14 days.

By hand you can delete planned and ended events at any time, a running one has to be ended first. What is deleted cannot be restored.
