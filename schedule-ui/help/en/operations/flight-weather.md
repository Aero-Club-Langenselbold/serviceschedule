---
title: Weather for the flight
summary: Wind barbs and forecast on the map, METAR and TAF, wind for the course calculation.
section: operations
order: 10
audience: member
modules: FLIGHT_PREPARATION
---
The [flight preparation](help:operations/flight-preparation) shows wind, temperature and clouds for today and the next three days, along with METAR and TAF of the airports nearby.

> The forecast is only a planning aid and does not replace the aviation weather briefing of the German Weather Service.

## Time and wind barbs {#map}

Choose day and hour above the map. Switch on {{t:flightPrep.weather.barbs}} and choose the height: ground, 1000, 1500, 2000 or 3000 m MSL.

![Map with wind barbs, above it day, hour, height and model](flight-weather-map.png)

The staff points to where the wind comes from. A short stroke stands for 5 knots, a long one for 10, a triangle for 50. A circle means almost no wind. Where the terrain is higher than the chosen height, there is no barb.

## Weather at a place {#place}

Tap the map and then {{t:flightPrep.weather.show}}. The forecast for this place at the chosen hour appears below the map.

![Forecast for a place with temperature profile, course of the day and METAR](flight-weather-place.png)

- **{{t:flightPrep.weather.cloudBase}}:** temperature minus dew point, times 125 m, above ground. With 16 °C and 8 °C that is 1000 m. The rule only holds when cumulus clouds form.
- **{{t:flightPrep.weather.profile}}:** temperature and dew point with the wind at every height. Where the lines come close, the air is humid.
- **{{t:flightPrep.weather.airports}}:** the reports within 120 km, word for word. METAR older than 90 minutes are marked as out of date.
- **{{t:flightPrep.thermals.title}}:** see [thermal maps](help:operations/flight-thermals#place).

## Wind for your route {#route}

With your [route](help:operations/flight-planning) and in the [course calculation](help:operations/course-calculation) you choose day and time of the departure under {{t:flightPrep.routeWeather.title}}. Every leg with an altitude then gets the mean wind at that altitude for about the time you fly it. For flights within the next two hours the QNH comes from the nearest METAR.

The values are shown in grey in the fields. **What you enter yourself takes precedence.** Direction and speed belong together: if you enter one, you need the other as well. If you clear both fields, the forecast applies again. Only your own entries are saved with the route. The [schedule](help:operations/flight-briefing#schedule) shows when you arrive.

## Source and age {#source}

Every display names the model and the model run it comes from and when it was loaded. The German Weather Service calculates both anew every three hours.

- **ICON-D2:** a fine grid for Germany and its neighbours, reaches two days.
- **ICON-EU:** coarser, reaches to the last day, at the end only every three hours.

{{t:flightPrep.weather.auto}} takes ICON-D2 as far as it reaches. If it says {{t:flightPrep.weather.outdated}}, no new run has arrived.

If something is missing, the page says why. If there are too many requests right now, try again later.
