---
title: Flight preparation
summary: View, filter and search airspaces, airfields and reporting points on the map.
section: operations
order: 8
audience: member
modules: FLIGHT_PREPARATION
---
The flight preparation shows airspaces, airfields and reporting points in Germany and its neighbouring countries. You find it in the menu {{t:nav.operations.menu}} and on the home page.

> The map is only an aid for planning. It replaces neither the official briefing nor AIP and NOTAM. Closures at short notice are not included. The link {{t:flightPrep.aipLink}} above the map leads to the official source.

![Map with airspaces, the layers beside it, the search on top](flight-preparation.png)

## Loading the map {#load}

The first time, the page asks whether it may load the map. The map images come directly from external providers, who see your IP address. Their names are above the button {{t:flightPrep.consent.load}}. The device then remembers that you agreed and only asks again when the provider changes.

## Looking at an airspace {#airspace}

Tap a place on the map. You see every shown airspace at this place, the lowest one first, each with kind, class, {{t:flightPrep.selection.upper}} and {{t:flightPrep.selection.lower}}. Heights are given as they are published:

- **MSL:** above sea level
- **AGL:** above ground
- **FL:** flight level at standard pressure. The metres behind it are therefore only a rough guide.
- **GND:** from the ground

For airfields you see elevation, frequency and runways. Filled reporting points are compulsory.

Airspaces only appear once you are close enough. If the map says that something is missing, zoom in.

## Layers and height filter {#layers}

Under {{t:flightPrep.layers.title}} you choose what the map shows. On a phone, a button beside the search opens the choice. {{t:flightPrep.groups.CLASS_E}} and {{t:flightPrep.groups.INFORMATION}} are off at first, because they lie nearly everywhere and cover the rest.

The {{t:flightPrep.layers.below}} hides airspaces that only begin above the chosen height. Your device remembers the choice.

> Check the height filter and the layers before you rely on the map. What is hidden is also missing when you tap.

## Planning a route {#route}

{{t:flightPrep.route.plan}} lets you set waypoints on the map. [Planning routes](help:operations/flight-planning) explains the rest. Wind triangle and compass heading are in the [course calculation](help:operations/course-calculation), which works without the map, too. [Schedule and flight briefing](help:operations/flight-briefing) are there as well.

## Weather {#weather}

Above the map you choose the hour of the forecast and show wind barbs. When you tap a place, {{t:flightPrep.weather.show}} shows temperature, cloud base, METAR and TAF. More under [Weather for the flight](help:operations/flight-weather). The [thermal maps](help:operations/flight-thermals) show climb rate, working height and cloud base.

## Searching {#search}

Enter at least two characters of an airfield, an ICAO code or a reporting point. A result takes you to the place.

## Age of the data {#age}

Below the map you see when the aviation data was loaded, in local time and UTC. It comes from openAIP, which is maintained by volunteers, and may contain errors. The page warns you when it is missing or older than a week. [{{t:flightPrep.sources.title}}](/flight-preparation/sources) names the origin of all maps, data and calculations.

## Privacy {#privacy}

[{{t:flightPrep.privacy.link}}](/flight-preparation/privacy) explains what external providers learn and what stays on your device. You can also withdraw your consent there.
