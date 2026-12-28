---
title: Flight operations
summary: Record the flight director, the flight instructors, the direction and the sector releases of the day, minutes as PDF.
section: operations
order: 7
audience: flight
modules: CHECKLISTS, WINCH
---
In the flight operations the flight director records who runs the operations, which flight instructor is in charge, which direction is flown and which sectors are released. You find them in the menu {{t:nav.operations.menu}} under {{t:nav.operations.flight}}. Flight directors and operations administrators run them (see [Setting up operations](help:operations/operations-settings#roles)), every member reads them.

> Every entry stays exactly as it was made. Nothing is changed or deleted, mistakes are put right with a correction. "Entered by" is always who is signed in.

## Starting the operations {#start}

Choose the direction (or {{t:flightOps.direction.later}}), the flight instructor if already known, and tap {{t:flightOps.start.button}}. You are then the flight director. The flight operations only cover today.

## Handing over {#director}

Only the flight director in charge enters the direction and the releases. To hand over, the new flight director signs in with their own account and taps {{t:flightOps.director.takeOver}}.

## Flight instructors {#instructors}

With {{t:flightOps.instructor.set}} or {{t:flightOps.instructor.change}} the flight director records which flight instructor is in charge today. This can be changed at any time, every change is recorded with its time. Under {{t:flightOps.instructor.second}} you can enter another one who may give flight orders as well. {{t:flightOps.instructor.nobody}} takes a flight instructor out again.

The [checklists](help:operations/checklists#instructor) confirmed from then on are assigned to the flight instructor of the day (not to the second one) for approval. Those already confirmed stay where they are. You can choose the members with a [service of the flight instructors](help:operations/operations-settings#roles).

## Direction {#direction}

The current direction is shown at the top. The buttons next to it change it; every change is recorded with its time. If the ropes have positions, the page shows below what the rope at each position is called in this direction, e.g. "Rope links (Stoffseil)". If the winch driver set a direction in the [winch book](help:operations/winch#direction), it is shown there too, and the rope names follow it.

## Sector releases {#releases}

{{t:flightOps.release.add}} enters a release:

- the sector (only those set up in the operations settings),
- the lower limit: GND or an altitude, and the upper limit, each as flight level (FL) or in ft MSL,
- who granted the release, e.g. the name of the air traffic controller,
- the time, if it was not now.

When a release is withdrawn, tap {{t:flightOps.withdraw.button}} next to it and enter who withdrew it.

## Contacts and documents {#contacts}

Flight directors and operations administrators see the contacts and emergency numbers (tap to call) and the documents of the operations settings below.

## Ending the operations {#end}

{{t:flightOps.end.button}} enters every open release as withdrawn and ends the flight operations. If nobody does, the application ends them shortly after midnight and withdraws the releases at the end of the day. If you fly again later the same day, just start the operations again.

## Corrections {#corrections}

If something was entered wrongly, tap {{t:flightOps.correction.button}} next to the entry in the course of the day. Say what it should have been (time, flight instructor, direction, altitudes or contact person), or switch on {{t:flightOps.correction.void}}, and give the reason. The original entry stays, struck through.

On the same day flight directors and operations administrators correct, afterwards only operations administrators.

## Minutes and logbook {#protocol}

{{t:flightOps.protocol}} downloads the minutes of the day with every entry and correction. Every day with flight operations is also in the [logbook](help:maintenance/logbook); open earlier days from there.

On a kiosk tablet in the operation "Flight operations" flight directors reach them as well.
