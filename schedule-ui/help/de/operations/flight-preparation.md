---
title: Flugvorbereitung
summary: Lufträume, Flugplätze und Meldepunkte auf der Karte ansehen, filtern und suchen.
section: operations
order: 8
audience: member
modules: FLIGHT_PREPARATION
---
Die Flugvorbereitung zeigt Lufträume, Flugplätze und Meldepunkte in Deutschland und den Nachbarländern. Du findest sie im Menü {{t:nav.operations.menu}} und auf der Startseite.

> Die Karte ist nur eine Planungshilfe. Sie ersetzt weder das offizielle Briefing noch AIP und NOTAM. Kurzfristige Sperrungen stehen hier nicht. Der Link {{t:flightPrep.aipLink}} über der Karte führt zur offiziellen Quelle.

![Karte mit Lufträumen, daneben die Ebenen, oben die Suche](flight-preparation.png)

## Karte laden {#load}

Beim ersten Mal fragt die Seite, ob sie die Karte laden darf. Die Kartenbilder kommen direkt von externen Anbietern, die dabei deine IP-Adresse sehen. Welche das sind, steht über dem Knopf {{t:flightPrep.consent.load}}. Danach merkt sich das Gerät deine Zustimmung und fragt nur wieder, wenn der Anbieter wechselt.

## Luftraum ansehen {#airspace}

Tippe auf eine Stelle der Karte. Du siehst alle eingeblendeten Lufträume an dieser Stelle, den untersten zuerst, jeweils mit Art, Klasse, {{t:flightPrep.selection.upper}} und {{t:flightPrep.selection.lower}}. Die Höhen stehen da, wie sie veröffentlicht sind:

- **MSL:** über Meereshöhe
- **AGL:** über Grund
- **FL:** Flugfläche bei Standarddruck. Die Meter dahinter sind deshalb nur ein Anhalt.
- **GND:** ab Boden

Bei Flugplätzen siehst du Höhe, Frequenz und Bahnen. Ausgefüllte Meldepunkte sind Pflichtmeldepunkte.

Für die Lufträume musst du nah genug heran. Sagt die Karte, dass etwas fehlt, vergrößere sie.

## Ebenen und Höhenfilter {#layers}

Unter {{t:flightPrep.layers.title}} wählst du, was die Karte zeigt. Auf dem Handy öffnet ein Knopf neben der Suche die Auswahl. {{t:flightPrep.groups.CLASS_E}} und {{t:flightPrep.groups.INFORMATION}} sind anfangs aus, weil sie fast überall liegen und den Rest verdecken.

Der {{t:flightPrep.layers.below}} blendet Lufträume aus, die erst über der gewählten Höhe beginnen. Dein Gerät merkt sich die Auswahl.

> Prüfe Höhenfilter und Ebenen, bevor du dich auf die Karte verlässt. Was ausgeblendet ist, fehlt auch beim Antippen.

## Strecke planen {#route}

Mit {{t:flightPrep.route.plan}} setzt du Wegpunkte auf der Karte. Wie es weitergeht, steht unter [Strecken planen](help:operations/flight-planning). Winddreieck und Kompasskurs berechnest du in der [Kursberechnung](help:operations/course-calculation), auch ohne Karte. Dort findest du auch [Zeitplan und Flugbriefing](help:operations/flight-briefing).

## Wetter {#weather}

Über der Karte wählst du die Stunde der Vorhersage und blendest Windfahnen ein. Tippst du auf eine Stelle, zeigt {{t:flightPrep.weather.show}} Temperatur, Basishöhe, METAR und TAF. Mehr unter [Wetter für den Flug](help:operations/flight-weather). Steigwert, Arbeitshöhe und Wolkenbasis zeigen die [Thermikkarten](help:operations/flight-thermals).

## Suchen {#search}

Gib mindestens zwei Zeichen eines Flugplatzes, ICAO-Codes oder Meldepunkts ein. Ein Treffer bringt dich an die Stelle.

## Stand der Daten {#age}

Unter der Karte steht, wann die Luftfahrtdaten geladen wurden, in Ortszeit und UTC. Sie kommen von openAIP, das Freiwillige pflegen, und können Fehler enthalten. Fehlen sie oder sind sie älter als eine Woche, warnt die Seite. [{{t:flightPrep.sources.title}}](/flight-preparation/sources) nennt die Herkunft aller Karten, Daten und Berechnungen.

## Datenschutz {#privacy}

[{{t:flightPrep.privacy.link}}](/flight-preparation/privacy) erklärt, was externe Anbieter erfahren und was auf deinem Gerät bleibt. Dort nimmst du deine Zustimmung auch zurück.
