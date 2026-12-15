---
title: Generating, editing and exporting a plan
summary: Have the assignments calculated, fill the gaps and pass the plan on.
section: schedules
order: 7
audience: schedule
modules: SCHEDULE
---
## Generating {#generate}

{{t:plan.actionLabels.generate}} assigns the members and publishes the plan right away. These rules apply:

- Only members who can or want to be on duty that day are assigned, and to one service a day at most.
- Requests come first.
- Nobody gets more services of a kind than their [maximum](help:members/list#ranges). The minimum numbers are met as far as possible.
- The services are spread evenly. If there is a tie, whoever had fewer in earlier plans is next.
- Two services of a member are about a week apart where possible.
- The [minimum age](help:schedules/services#create) of the service is respected.

> Generating again replaces all entries, also those changed by hand. If the plan is already published, the members see new assignments afterwards.

## Services not filled {#unfilled}

If there are not enough people, a window after generating shows which services are not fully staffed. Write them down or open the plan right away with {{t:plan.unfilled.edit}} and enter somebody by hand.

## Changing by hand {#edit}

{{t:plan.actionLabels.final}} opens the assignments. There schedule administrators can swap, add and remove members per service and comment on every day. Every change is saved on its own and visible to everybody at once.

## Closing a plan {#close}

Once the assignments are right, you can close a published plan with {{t:plan.actionLabels.close}}. After that it can no longer be generated again, changed by hand, commented on or deleted, not even by schedule administrators. The availability answers stay as they are, too. Viewing, downloading and evaluating it still works.

> Closing cannot be undone. First check that all services are staffed correctly.

## Passing on and evaluating {#export}

- {{t:plan.actionLabels.pdf}}: to put on the notice board, with name and logo of the club and the comments of the days
- {{t:plan.actionLabels.csv}}: one file per service for a spreadsheet
- {{t:plan.actionLabels.statistics}}: [who is assigned how often](help:statistics/overview#schedule)

## Deleting {#delete}

Deleting a plan also removes its availability answers and services, including those under {{t:nav.plan.mine}} of the members. A closed plan cannot be deleted.
