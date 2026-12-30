---
title: Course calculation
summary: Calculate wind triangle, compass heading and flight time for every leg.
section: operations
order: 12
audience: member
modules: FLIGHT_PREPARATION
---
The course calculation works out for every leg what to steer on the compass and how long you fly. You find it in the [flight preparation](help:operations/flight-preparation). You do not need the map for it.

![A leg with its entries, the result and the wind triangle](course-calculation.png)

## Filling in a leg {#leg}

1. Choose an aircraft from the list, or {{t:flightPrep.aircraft.other}} and enter the values yourself. If there are values with water ballast, you switch them on below.
2. Enter {{t:flightPrep.sheet.windFrom}}, {{t:flightPrep.sheet.windSpeed}} in knots and {{t:flightPrep.sheet.tas}} in km/h.
3. Course, distance and variation come from the map if you have [set waypoints](help:operations/flight-planning) there. Otherwise you enter them. A value you enter always goes first, an emptied field takes the calculated one again.

{{t:flightPrep.sheet.applyToAll}} copies altitude, wind, speeds and QNH to the other legs.

If you choose a departure under {{t:flightPrep.routeWeather.title}}, the [forecast](help:operations/flight-weather#route) fills in the wind. The model and model run it comes from are shown below the fields. Otherwise you enter it by hand.

> Compare the wind with the weather briefing for your altitude.

## How it is calculated {#formula}

- **{{t:flightPrep.sheet.correction}}:** how far you steer into the wind. Plus means to the right, minus to the left.
- **{{t:flightPrep.sheet.heading}}:** course plus wind correction angle.
- **{{t:flightPrep.sheet.magneticHeading}}:** minus the variation, east is plus.
- **{{t:flightPrep.sheet.compassHeading}}:** minus the deviation. This is what you have to read on the compass.
- **{{t:flightPrep.sheet.reverseHeading}}:** the heading back in the same wind.

There is no compass heading without a deviation. If the aircraft has no table, enter the value from the card at the compass. {{t:flightPrep.sheet.impossible}} means that the wind is too strong for the airspeed.

All values are calculated exactly and only rounded when shown.

## Wind triangle {#triangle}

True north is on top. The heading has one arrow, the course over ground two, the wind three. The scale is below.

## Schedule and printing {#print}

With a departure the [schedule](help:operations/flight-briefing#schedule) below shows the arrival at every waypoint. {{t:flightPrep.print.title}} prints the form with map, weather and wind triangles or [saves it as PDF](help:operations/flight-briefing#print).

## Converting units {#units}

At the bottom you convert knots, miles, feet and climb rates. The rule of thumb for mental arithmetic is next to it, the calculation is exact.
