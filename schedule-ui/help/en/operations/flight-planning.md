---
title: Planning routes
summary: Set waypoints, check airspaces, save, share, import and export routes.
section: operations
order: 9
audience: member
modules: FLIGHT_PREPARATION
---
On the map of the [flight preparation](help:operations/flight-preparation) you create a route from waypoints. Below the map you see course, distance and variation of every leg.

> The planning is only an aid. It replaces neither the official briefing nor AIP and NOTAM.

![Map with a route, waypoints and airspaces below](flight-route.png)

## Setting waypoints {#points}

1. Tap {{t:flightPrep.route.plan}} and then the map, one point after the other. Close to an airfield or reporting point the waypoint snaps to it.
2. Drag a point to move it.
3. Below the map you name the points, change their order or remove them.
4. Tap {{t:flightPrep.route.plan}} again to look at airspaces.

{{t:flightPrep.route.close}} appends the starting point. {{t:flightPrep.route.reverse}} turns the route around.

The course applies to the middle of the leg, as you would measure it on a chart. The application calculates the variation for the same point. {{t:flightPrep.sheet.title}} leads to [wind and compass heading](help:operations/course-calculation).

## Airspaces along the route {#airspaces}

The list shows for every leg which airspaces you touch and on which kilometres. Every leg needs an {{t:flightPrep.sheet.altitude}} in the course calculation for this.

- **{{t:flightPrep.check.relations.INSIDE}}:** The route leads through the airspace.
- **{{t:flightPrep.check.relations.NEAR}}:** You get closer than 2 km or 300 m in height.
- **{{t:flightPrep.check.relations.UNKNOWN}}:** The altitude is missing or the limit cannot be converted reliably.

The switch shows airspaces above and below you, class E and information regions.

> The check assumes a constant altitude. It does not know climbs, glides or detours while circling. Keep your distance yourself.

## Saving and sharing {#save}

The route on the screen stays on your device until you clear it. {{t:flightPrep.route.save}} stores it with your account, so you have it on every device. Under {{t:flightPrep.route.library}} you open and delete routes.

Only you see private routes. With {{t:flightPrep.route.shared}} all members see it. Only you can change it, others open a copy. When your membership ends, shared routes stay in the club.

## CUP and GPX {#files}

Under {{t:flightPrep.route.files}} you read waypoints and tasks from a CUP file, e.g. from SeeYou. A task replaces the route, single waypoints are appended. The other way round you save your route as CUP for glide computers or as GPX for other devices. The files do not leave your device.
