---
title: Setting up the flight preparation
summary: Store the API key for airspaces, change and check the addresses of the interfaces.
section: operations
order: 14
audience: flightPreparation
modules: FLIGHT_PREPARATION
---
Flight preparation admins decide where maps and data come from under {{t:nav.settings}} in the tab {{t:settings.tabs.flightPreparation}}. [Administrators grant](help:members/users#permissions) the right {{t:users.permissionNames.PERMISSION_FLIGHT_PREPARATION_MANAGE}}.

![Settings of the aviation data with address, key and age](settings-flight-preparation.png)

## Airspaces from openAIP {#openaip}

Without an API key the map stays empty. Set it up like this:

1. Create a free account on openaip.net and an API key there.
2. Enter it under {{t:settings.sections.aviationData}} and save. The first loading starts at once and takes some minutes.
3. Check {{t:flightPrep.settings.dataLoaded}}. From then on the server loads the data anew every night.

{{t:flightPrep.settings.loadNow}} fetches the data in between. If loading fails, the former data stays and the reason is shown here.

> The data of openAIP may only be used non-commercially (CC BY-NC 4.0). Mind the terms of the provider.

{{t:flightPrep.settings.kinds.AIP_LINK.name}} holds the address the link above the map leads to.

## Aircraft {#aircraft}

Under {{t:settings.sections.aircraft}} you keep the values of the aircraft members choose in the [course calculation](help:operations/course-calculation): the performance from the flight manual and the deviation table.

- **{{t:flightPrep.aircraft.ofClub}}:** all aircraft of the [overview](help:maintenance/overview) are in the list already. You only enter the values, type and registration come from there. Maintenance and operations administrators can also do this when they edit the aircraft.
- **{{t:flightPrep.aircraft.add}}:** for aircraft that are not in the overview, e.g. private ones.

If the aircraft flies differently with water ballast, switch on {{t:flightPrep.aircraft.ballast}}. Enter the amount and the values that differ, usually the speeds and the minimum sink. For empty fields the values without ballast apply.

![Form with performance and deviation table](settings-flight-aircraft.png)

The deviation is the magnetic heading minus the compass heading. If the card at the compass says “for 090° steer 088°”, enter +2 at 090°. {{t:flightPrep.aircraft.everyThirty}} creates the usual twelve rows. Rows without a value are not saved, between the entries the value is averaged.

> Check the table after every compass swing. Stored routes keep the values they were planned with.

## Weather {#weather}

The [weather](help:operations/flight-weather) works without a key and without further setup.

- **{{t:flightPrep.settings.kinds.OPEN_METEO.name}}:** wind and forecast. When it is switched off, wind barbs and forecast disappear and the members enter the wind themselves.
- **{{t:flightPrep.settings.kinds.AVIATION_WEATHER.name}}:** METAR and TAF.
- **{{t:flightPrep.settings.kinds.DWD.name}}:** the models for the [thermal maps](help:operations/flight-thermals). The server looks for new data every ten minutes. The first maps appear a few minutes after the module is switched on. When it is switched off, they disappear.

> Open-Meteo is only free for non-commercial use and limited to 10,000 requests a day. The server keeps to that. With a paid plan, enter its address and key.

## When a source fails {#monitoring}

When a source delivers nothing any more, the top of the tab says so with the reason and since when. If it lasts longer than 20 hours, flight preparation admins and administrators get one [notification](help:start/notifications). It disappears as soon as data arrives again.

- Meanwhile members see the latest data with its age or a note that something is missing.
- {{t:flightPrep.settings.runs}} shows which model runs the maps use right now.
- If the server lacks space, contact its operator.

## Maps {#maps}

The browsers of the members load {{t:flightPrep.settings.kinds.BASE_MAP.name}} and {{t:flightPrep.settings.kinds.TERRAIN.name}} directly from the provider. If you enter another one, the privacy page names it by itself and every member has to agree again. If you switch both off, nothing goes to other servers and the airspaces lie on an empty area.

## Addresses and keys {#addresses}

The defaults usually fit. You only need another address for a mirror or a server of your own that answers in the same way.

- Only public https addresses are allowed.
- {{t:flightPrep.settings.check}} tests the stored address, so save first.
- {{t:flightPrep.settings.reset}} restores the original address. A key that belonged to the other address is removed.
- A key is stored encrypted and never shown again. When you change the address, you have to enter it again.
