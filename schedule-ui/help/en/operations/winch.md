---
title: Winch book
summary: Set the direction, count launches, record incidents and note the condition of the ropes.
section: operations
order: 3
audience: winch
modules: WINCH
---
![The winch book of today](winch.png)

## Who may use it? {#access}

The winch book is open to winch drivers, that is, members with the service of the winch drivers. The winch book administrators may use it too, these are maintenance and operations administrators. Whoever enters something today counts as a winch driver of the day.

## Direction {#direction}

Under {{t:winch.direction.label}} you set the direction the winch works in today. You can do so even if no flight operations are running. You choose from the directions of the [operations settings](help:operations/operations-settings#directions).

If the ropes follow the operating direction, the one you set always counts, even if the flight director enters another one. If no winch driver has set a direction, the one of the flight director counts. {{t:winch.direction.clear}} makes it count again. The [flight operations](help:operations/flight-operations) and their minutes do not change.

## Counting launches {#launches}

After every launch, tap {{t:winch.launches.count}} at the rope that was used. This also works on several devices at the same time. Lost count? Enter the right number in the field and save. The total shows how many launches the rope has done.

## Recording an incident {#incident}

1. Tap {{t:winch.addIncident}} at the rope and choose the kind, a rope break for example.
2. Answer the questions.
3. Enter the material used. It is deducted from the [inventory](help:maintenance/inventory).
4. Tap {{t:winch.record}}.

The warning {{t:winch.materials.incompatible}} appears if you mix parts that do not belong together. Check then whether you took the right ones.

If the ropes lie at fixed positions (see [rope positions](help:operations/operations-settings#ropes)), a rope is called e.g. "Rope links (Stoffseil)"; if the positions follow the direction, today's [direction](help:operations/winch#direction) counts. Every incident keeps where the rope lay at the time.

You can delete your own incidents and photos of today.

## Remarks and photos {#remarks}

Write down anything noticeable about the winch or a rope and add photos of the rope. If somebody else has changed the remark in the meantime, their version is loaded first.

## Winch students {#training}

Under {{t:winch.training.title}} winch instructors enter which student did how many launches with them. Read more under [Winch training](help:operations/winch-training).

## Defects, checklists, logbook {#links}

If the winch is linked to the defect book, you can report a defect here directly, see the open defects and reach its checklists.

Earlier days are in the {{t:winch.logbook}}. Only winch book administrators can change them, and only remarks, launches and training. They can delete incidents and photos of earlier days but not add any.
