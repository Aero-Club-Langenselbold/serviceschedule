---
title: Schedule and flight briefing
summary: Calculate the arrival at every waypoint and print everything about the flight or save it as PDF.
section: operations
order: 13
audience: member
modules: FLIGHT_PREPARATION
---
Once your [route](help:operations/flight-planning) is ready, the schedule tells you when you arrive where. The flight briefing puts everything on paper or into a PDF. You find both in the [course calculation](help:operations/course-calculation).

> Both are only an aid for planning. Get the official briefing with NOTAM and the aviation weather briefing before the flight.

## Schedule {#schedule}

![Schedule with arrival times, expected thermals and a warning](flight-schedule.png)

1. Choose day and time of the departure under {{t:flightPrep.routeWeather.title}}. It is the time above the first waypoint.
2. Enter {{t:flightPrep.sheet.tas}} and {{t:flightPrep.sheet.climb}} for every leg. {{t:flightPrep.schedule.adopt}} fills empty fields with the value of the [thermal maps](help:operations/flight-thermals).
3. Read the arrival at every waypoint under {{t:flightPrep.schedule.title}}.

With a climb rate the schedule includes the time for circling: you climb back the height you lose while gliding. How much that is follows from {{t:flightPrep.aircraft.glideRatio}} and {{t:flightPrep.aircraft.glideSpeed}} of the aircraft. The wind carries you along while you circle, too. Without a climb rate you fly straight on. Launch, final glide and detours are not included.

This is why the schedule takes longer than the {{t:flightPrep.sheet.duration}} of the course calculation. That one stays without circling, so it matches the calculation by hand.

A red line warns you when the usable thermals end before you arrive, have not started at departure or do not develop on that day.

> The thermals are estimated for the middle of each leg. Plan with reserves.

## Printing the flight briefing {#print}

{{t:flightPrep.print.title}} at the end of the course calculation opens the print view. It holds map, schedule, form, airspaces, METAR and TAF at start and destination and the wind triangles. Deselect what you do not need at the top.

1. Wait until map and weather are loaded.
2. Tap {{t:flightPrep.print.print}}.
3. Choose a printer or save it as PDF. On a phone you do this in the share menu or the print preview.

Choose 100 % if you want to measure the wind triangles. The line at the end is then exactly 5 cm long.

Every part names its source, the model run and the time it was loaded. A briefing ages: print it anew shortly before the flight. The map only appears if you [agreed to load it](help:operations/flight-preparation#load).
