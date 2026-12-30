---
title: Thermal maps
summary: Climb rate, working height, cloud base, clouds and overdevelopment on the map.
section: operations
order: 11
audience: member
modules: FLIGHT_PREPARATION
---
The [flight preparation](help:operations/flight-preparation) estimates the thermals for today and the next three days. It is based on the weather models of the German Weather Service (DWD).

> All values are estimates and have not been compared with real flights yet. They replace neither the aviation weather briefing nor your look at the sky.

## Choosing a map {#map}

Choose above the map under {{t:flightPrep.thermals.map}} what you want to see, then day and hour. There are maps for every day from 05:00 to 19:00 UTC.

![Map with climb rates, above it day, hour and the meaning of the colours](flight-thermals-map.png)

- **{{t:flightPrep.thermals.layers.CLIMB}}:** estimated mean climb while circling. 1.0 m/s for the sink of the glider is already taken off.
- **{{t:flightPrep.thermals.layers.CEILING}}:** how high the thermals carry, at most up to the cloud base.
- **{{t:flightPrep.thermals.layers.CLOUD_BASE}}:** base of the cumulus clouds, also where the thermals below are too weak to climb. **{{t:flightPrep.thermals.codes.BLUE}}** means: the air rises, but no clouds show where.
- **{{t:flightPrep.thermals.layers.COVER}}:** all clouds, also the ones without thermals. The colour shows the climb rate, from grey (no climb) through light orange to dark brown. The stronger it is, the denser the clouds.
- **{{t:flightPrep.thermals.layers.HINTS}}:** see [notes](help:operations/flight-thermals#hints).

Where there is no colour, there is nothing to show. For the climb rate that means: the thermals are too weak. For the clouds it means: the sky is almost clear, blue thermals are still possible.

![Map with clouds in the colours of the climb rate, grey where there are no thermals](flight-thermals-clouds.png)

## Thermals at a place {#place}

Tap the map and then {{t:flightPrep.weather.show}}. Below the weather you find the values of the chosen hour and the course of the day.

![Thermals at a place with climb rate, working height, cloud base and course of the day](flight-thermals-place.png)

**{{t:flightPrep.thermals.condensation}}** is the check of the cloud base: temperature minus dew point, times 125 m. If the two are far apart, the forecast is less certain.

## Notes {#hints}

- **{{t:flightPrep.thermals.codes.SPREADING}}:** cumulus clouds spread and cover more than five eighths of the sky. The ground lies in the shade and the thermals get weaker.
- **{{t:flightPrep.thermals.codes.SHOWERS}}:** precipitation is forecast, or the air is unstable enough for showers.
- **{{t:flightPrep.thermals.codes.THUNDERSTORMS}}:** the air is very unstable. Without this note thunderstorms are still not ruled out.

## How certain is it? {#limits}

The climb rate follows from the heat the ground gives to the air and from the depth of the mixed layer. The model works with means over several square kilometres. It sees many things only roughly or not at all:

- **Ground:** after rain, wet ground heats up less. Dry fields, woods and villages heat differently.
- **Water:** small lakes and river valleys are missing in the model.
- **Terrain:** slope lift and valley winds are not included.

{{t:flightPrep.thermals.uncertain}}: the first two days come from the fine ICON-D2, after that the coarser ICON-EU takes over. It works out its cloud base in another way, so it can only roughly be compared with that of the first day. {{t:flightPrep.thermals.interpolated}}: on the last day the model only calculates every three hours, the hours between are averaged.

## Source and age {#source}

The data comes from the German Weather Service. Our server loads the model data and turns it into the maps. Model and model run stand below every display. If it says {{t:flightPrep.weather.outdated}}, no new run arrived. The server deletes hours that are over.
