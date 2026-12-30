# Modul Segelflug-Flugvorbereitung: Datenquellen und Umsetzungsplan

29\. Dez. 2026 · @Christian

## Empfehlung

Baut das Modul mit einem Java-Backend und einer Vue-Oberfläche, ausschließlich auf öffentlich verfügbaren Daten. Die Nutzung ist nicht kommerziell.

| Baustein | Wahl |
| --- | --- |
| Backend | Modul `FLIGHT_PREPARATION` in der bestehenden `schedule-api` (Java 25, Spring Boot 4.2) |
| Oberfläche | Seiten in der bestehenden `schedule-ui` (Nuxt 4, Nuxt UI), MapLibre GL JS für die Karte |
| Grundkarte und Luftfahrtdaten | OpenFreeMap und openAIP |
| Thermik heute und morgen | ICON-D2 vom DWD, selbst aufbereitet |
| Thermik Tag 3 und 4 | ICON-EU vom DWD |
| Wind und Punktprognose | Open-Meteo |
| METAR und TAF | aviationweather.gov |

**Größtes technisches Risiko, in Phase 0 ausgeräumt:** Java liest die DWD-Dateien auf dem Dreiecksgitter mit netCDF-Java (siehe [Ergebnis Phase 0](#ergebnis-phase-0)).

**Stand:** Phase 0 bis 5 sind umgesetzt (siehe [Ergebnis Phase 1](#ergebnis-phase-1), [Phase 2](#ergebnis-phase-2), [Phase 3](#ergebnis-phase-3), [Phase 4](#ergebnis-phase-4) und [Phase 5](#ergebnis-phase-5)), der Test mit Segelfliegern und der Vergleich der Steigwerte mit IGC-Flügen stehen noch aus. Phase 5 ist noch nicht freigegeben. Entschieden ist ein Teil der Fragen, siehe [Entscheidungen](#entscheidungen) und [Offene Entscheidungen](#offene-entscheidungen). Branch: `flight-preparation`.

## Wetterschnittstellen

Zwei Quellen liefern die Prognosen und eine dritte die Flugplatzmeldungen, alle ohne Bezahlung.

| Quelle | Liefert | Zugang und Bedingung |
| --- | --- | --- |
| [DWD Open Data](https://opendata.dwd.de) | Modellfelder für Thermikkarten | GRIB2-Dateien, ohne Anmeldung, mit Quellenangabe |
| [Open-Meteo](https://open-meteo.com/en/docs/dwd-api) | Wind je Höhe und Punktprognose als JSON | ohne Schlüssel, nichtkommerziell [bis 10.000 Abfragen pro Tag](https://open-meteo.com/en/pricing), mit Quellenangabe |
| [aviationweather.gov](https://aviationweather.gov/data/api/) | METAR und TAF | ohne Schlüssel, serverseitig abrufen und zwischenspeichern |

## Offene Daten des DWD

Die Modelldaten sind frei nutzbar, die fertigen Segelflugberichte dagegen nicht zur Weiterverbreitung.

| Daten | Verfügbar | Nutzung auf eurer Seite |
| --- | --- | --- |
| ICON-D2 und ICON-EU (GRIB2) | [Open Data](https://opendata.dwd.de), ohne Anmeldung | ja, mit Quellenangabe |
| Radar, Warnungen, Stationsmessungen | Open Data und DWD-Kartendienste | ja, mit Quellenangabe |
| GAFOR-Vorhersage Segelflug, Ballon, Flugwetterübersicht | kostenlos auf der DWD-Website, nur deutsch | **nein**: Inhalte dürfen [weder kopiert noch verlinkt](https://www.dwd.de/DE/fachnutzer/luftfahrt/teaser/luftsportberichte/luftsportberichte_node.html) werden |

**Wichtig für den Agenten:** Der DWD hat die alten Verzeichnisse nach dem 30.11.2026 abgeschaltet.

- Neue Pfade: `weather/nwp/v1/m/<Modell>/p/<PARAMETER>/r/<Laufzeit>/s/PT<HHH>H<MM>M.grib2`, der Doppelpunkt der Laufzeit als `%3A`. Felder mit Höhe haben davor `lvt1/<Leveltyp>/lv1/<Level>/`.
- Die Daten liegen nur noch [auf dem Dreiecksgitter](https://github.com/signalkuppe/weathermaps/pull/1) vor. Die Zellmittelpunkte kommen aus den Feldern `CLAT` und `CLON`.
- Ältere Bibliotheken und Anleitungen mit `regular-lat-lon` funktionieren nicht mehr.

Diese Felder liegen auf dem Server (geprüft am 29.12.2026). Die Modelle unterscheiden sich:

| Zweck | ICON-D2 | ICON-EU |
| --- | --- | --- |
| Obergrenze der Thermik | `HTOP_DC` (m MSL), `MH` (m über Grund) | ebenso |
| Quellbewölkung | `HBAS_SC`, `HTOP_SC`, `CLCL` | `HBAS_CON`, `HTOP_CON`, `CLCL`; **kein** `HBAS_SC`/`HTOP_SC` |
| Überentwicklung | `CAPE_ML`, `CIN_ML`, `TOT_PREC` | ebenso |
| Heizung für Steigwerte | `ASHFL_S`, `T_2M`, `TD_2M` | ebenso |
| Wind | `U_10M`, `V_10M`; `U`, `V` auf Druckflächen (Leveltyp 100: 950, 850, 700 hPa …) | ebenso, Druckflächen feiner gestuft |

## Karten, Lufträume und Flugplätze

OpenStreetMap liefert die Grundkarte, die Luftfahrtinformationen müssen aus anderen Quellen darüber gelegt werden.

| Ebene | Quelle | Bedingung |
| --- | --- | --- |
| Grundkarte | [OpenFreeMap](https://openfreemap.org) (Vektorkacheln) | kommerziell erlaubt, später selbst hostbar |
| Alternative | `tile.openstreetmap.org` | [strenge Nutzungsregeln](https://operations.osmfoundation.org/policies/tiles/), kein Vorabladen für offline, daher nicht empfohlen |
| Gelände und Schummerung | [Mapterhorn](https://mapterhorn.com/data-access/) | Lizenz je Höhendatensatz prüfen |
| Lufträume, Flugplätze, Meldepunkte, Hotspots | [openAIP](https://openaip.net) mit API-Schlüssel | CC BY-NC 4.0 |
| METAR und TAF | [aviationweather.gov](https://aviationweather.gov/data/api/) | ohne Schlüssel, serverseitig abrufen und zwischenspeichern |
| NOTAM und amtliche Karten | [DFS AIS-Portal](https://ais.dfs.de/pilotservice/service/information/disclaimer/disclaimer.jsp) | geschützt, andere Nutzung braucht Genehmigung: nur verweisen |

**openAIP:** Der Schlüssel geht im Header `x-openaip-api-key` mit, die Schnittstelle begrenzt die Abfragen (Grenze nicht beziffert). Die Lizenz CC BY-NC 4.0 passt zur nichtkommerziellen Nutzung. Die Seite muss openAIP als Quelle nennen.

Luftraumdaten aus offenen Quellen können veraltet oder unvollständig sein. Die Karte muss den Datenstand anzeigen und auf AIP und NOTAM als verbindliche Quellen hinweisen.

## Funktionsumfang

Der Pilot soll in einer Ansicht Tag und Uhrzeit wählen, die Thermik sehen, eine Strecke zeichnen und für jeden Schenkel Kurs, Vorhalt und Zeit ablesen.

| Funktion | Inhalt | Priorität |
| --- | --- | --- |
| Zeitleiste | heute und 3 Folgetage, stündlich (am letzten Tag teils dreistündlich), mit Anzeige des Modelllaufs | Muss |
| Thermikkarte | Steigwert, Arbeitshöhe, Wolkenbasis, Bedeckung, Überentwicklung | Muss |
| Windkarte | Windfahnen für Boden, 1000, 1500, 2000 und 3000 m MSL | Muss |
| Streckenplanung | Wendepunkte klicken, Flugplätze suchen, CUP einlesen | Muss |
| Winddreieck | zeichnerisch auf der Karte und als eigener Rechner | Muss |
| Luftraumprüfung | Schnitte der Strecke mit Lufträumen und deren Höhen | Muss |
| Punktprognose | Tagesverlauf und vertikales Temperaturprofil am angeklickten Ort | Soll |
| Zeitplan | Abflugzeit wählen, Ankunft je Wendepunkt, Warnung vor Thermikende | Soll |
| Export | CUP, GPX, Briefing als PDF | Soll |
| Endanflug und Polare | MacCready, Gleitbereich bis zum Platz | Kann |
| Abgleich mit Flügen | IGC-Dateien gegen die Prognose legen | Kann |

**Winddreieck.** Es läuft vollständig im Browser und rechnet alle Zeilen des [Formblatts Kursberechnung](#formblatt-kursberechnung). Mit Kurs über Grund *K*, Eigengeschwindigkeit *V* (TAS), Wind aus Richtung *D* mit Stärke *W*:

```latex
l = \arcsin\left(\frac{W \sin(D-K)}{V}\right), \quad SK = K + l, \quad GS = V\cos(l) - W\cos(D-K)
```

Prüffall: K = 090°, V = 100 km/h, Wind aus 360° mit 20 km/h ergibt Vorhaltewinkel −11,5°, Steuerkurs 078,5° und 98 km/h über Grund. Ist der Querwind größer als *V* oder GS nicht positiv, zeigt die Oberfläche „Strecke nicht fliegbar“.

### Formblatt Kursberechnung

Rechner und Ausdruck folgen dem Formblatt „Kursberechnung“ der Navigationsausbildung: eine Spalte je Schenkel, dieselben Zeilen, dieselben Kürzel und Vorzeichen. Das Formblatt hat vier Schenkel, das Modul begrenzt die Zahl nicht.

| Zeile | Herkunft |
| --- | --- |
| Strecke von, nach | aus der Karte oder von Hand |
| Flughöhe [m] | Eingabe, bestimmt die Höhe des Windes |
| Wind, rechtweisend [° / kt] | Eingabe, ab Phase 3 aus der Prognose vorbelegt |
| Rechtweisender Kartenkurs RwK | aus der Karte oder Eingabe |
| Luvwinkel L | **berechnet**, Wind von rechts +, von links − |
| Rechtweisender Steuerkurs RwSK | **berechnet**: RwK + L |
| Ortsmissweisung OM (Var) | **berechnet** aus dem World Magnetic Model, überschreibbar, Ost +, West − |
| Missweisender Steuerkurs MwSK | **berechnet**: RwSK − OM |
| Deviation δ (Dev) | aus der Deviationstabelle des Flugzeugs (abhängig vom MwSK) oder Eingabe |
| Kompasssteuerkurs KSK | **berechnet**: MwSK − δ |
| Distanz [km] | **berechnet** aus der Karte oder Eingabe |
| Mittleres Steigen Vst [m/s] | Eingabe |
| Eigengeschwindigkeit TAS, Ve [km/h / kt] | Eingabe |
| Grundgeschwindigkeit GS, Vg [km/h / kt] | **berechnet** |
| Flugdauer | **berechnet** aus Vg und Distanz, dazu die Summe aller Schenkel |
| Luftdruck [hPa] | Eingabe, ab Phase 3 aus dem METAR vorbelegt |

- **Kopf:** Flugzeug, Kennzeichen, bestes Gleiten, geringstes Sinken und bestes Steigen jeweils mit Geschwindigkeit, Wetterlage, Bemerkungen.
- **Umrechnungen:** NM/km, kt/km/h, MPH/km/h, m/ft und m/s/ft/min. Gerechnet wird mit den genauen Faktoren. Die Faustformeln des Formblatts (etwa kt → km/h: mal 2 minus 10 %) stehen als Merkhilfe daneben.
- **Zeichnung:** Kompassrose, rechtweisend Nord oben, Maßstab 1 cm = 10 km/h. RwSK mit einem, RwK mit zwei, Wind mit drei Pfeilen. Im PDF maßstäblich, damit man nachmessen kann.
- **Vst:** Das Formblatt rechnet die Flugdauer nur aus Vg und Distanz. Vst steht deshalb als Angabe dabei und geht erst in den Zeitplan (Phase 5) ein, damit das Blatt mit der Handrechnung übereinstimmt.
- **Umkehrkurs:** RwK + 180° − L als Zusatz je Schenkel.

Prüffälle für die Tests:

1. Der Fall oben, dazu OM = +4° und δ = −2°: MwSK 074,5°, KSK 076,5°.
2. Das Beispiel „Flugplanung“ aus der [SPL-Theorie, Kapitel 9.4.5](https://segelfliegenausbildung.de/index.php/theoretische-spl-ausbildung/9-navigation/9-4-koppelnavigation): Ve 70 km/h, Wind 300° mit 20 km/h, OM 3° Ost, nachgerechnet:

| Schenkel | RwK | Distanz | L | RwSK | MwSK | Vg | Flugdauer |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Aichach – Stillberghof | 322° | 36 km | −6,1° | 315,9° | 312,9° | 51,1 km/h | 42 min |
| Stillberghof – Eichstätt | 057° | 30 km | −14,7° | 042,3° | 039,3° | 76,8 km/h | 23 min |
| Eichstätt – Aichach | 184° | 45 km | +14,9° | 198,9° | 195,9° | 76,4 km/h | 35 min |

Der Umkehrkurs auf dem dritten Schenkel ist 349°. Dieser Wert und die Flugzeit des ersten Schenkels (42 min) stehen so auch in der Quelle.

### Fachliche Grundlagen aus der SPL-Theorie

Maßgeblich für Begriffe und Rechenwege sind [Meteorologie](https://segelfliegenausbildung.de/index.php/theoretische-spl-ausbildung/3-meteorologie) und [Navigation](https://segelfliegenausbildung.de/index.php/theoretische-spl-ausbildung/9-navigation) der DAeC-Lernplattform. Texte und Abbildungen werden nicht übernommen, die Hilfe darf auf die Kapitel verweisen. Daraus folgt für das Modul:

| Thema | Folge für das Modul | Phase |
| --- | --- | --- |
| Wendepunkte etwa 30 Minuten auseinander, eindeutig erkennbar | Entfällt: Der Hinweis bei längeren Schenkeln ist seit dem 30.12.2026 wieder entfernt | 2 |
| Auffang- und Leitlinien | Freitext je Schenkel, erscheint im Briefing | 2 |
| Endanflug: (Höhe − Platzhöhe − Ankunftshöhe) × Gleitzahl | einfache Rechnung ohne Wind; Prüffall 1100 m, 436 m, 200 m, Gleitzahl 40 = 18,6 km | Kann |
| Basishöhe = (Temperatur − Taupunkt) × 125 m über Grund | Gegenprobe der Wolkenbasis; Prüffall 16 °C und 8 °C = 1000 m | 3 und 4 |
| Blauthermik: Kondensationsniveau wird nicht erreicht | eigene Kennzeichnung statt fehlender Wolkenbasis | 4 |
| Ausbreitung unter einer Inversion, Überentwicklung | getrennte Hinweise: Abschirmung und Gewittergefahr | 4 |
| Bodenfeuchte, Gewässer und Bewuchs beeinflussen die Thermik | Grenze der Schätzung, in der Hilfe erklären | 4 |
| Vorhersage wird ungenauer, je kleinräumiger und später | Tag 3 und 4 sichtbar als unsicherer kennzeichnen | 4 |
| Pflicht zur Flugvorbereitung nach SERA.2010 | Briefing nennt Quelle, Modelllauf und Abrufzeit; es ersetzt kein amtliches Briefing | 5 |

## Auftrag an den Coding-Agenten

Gib dem Agenten dieses ganze Dokument und lass ihn eine Phase nach der anderen abarbeiten, mit deiner Abnahme dazwischen.

### Technische Vorgaben

- Backend: neues Paket `flightprep` in der `schedule-api`. Kein Python und keine weiteren Laufzeiten.
- Frontend: Seiten und Komponenten in der `schedule-ui`, Texte in Deutsch und Englisch. Kartenbibliothek ist MapLibre GL JS.
- Daten: das vorhandene PostgreSQL 17 **ohne PostGIS**. Das Datenbankimage enthält es nicht, und die Tests laufen auf H2. Geometrien als GeoJSON in der Datenbank, Schnitte mit JTS in Java. Rasterdaten als Dateien.
- GRIB2: [netCDF-Java](https://docs.unidata.ucar.edu/netcdf-java/current/userguide/using_netcdf_java_artifacts.html) mit `cdm-core`, `grib` und `libaec-native`.
- Die Oberfläche spricht für Wetter und Luftfahrtdaten nur mit dem eigenen Backend. Kartenkacheln lädt sie direkt.
- Es gelten die Regeln der `CLAUDE.md`, insbesondere Vereinstrennung, Module, Datenexport, Hilfe und Tests.

| Teil von `flightprep` | Aufgabe |
| --- | --- |
| `ingest` | DWD-Läufe erkennen, laden, umrechnen |
| `forecast` | Kacheln, Punktabfragen, Open-Meteo-Adapter |
| `aviation` | openAIP-Import, Luftraumschnitte, METAR und TAF |
| `planning` | Strecken, Formblatt, CUP und GPX |
| `settings` | Schnittstellen des Vereins |

### Modul, Rolle und Einstellungen

**Modul:** `FLIGHT_PREPARATION` („Flugvorbereitung“) verhält sich wie jedes andere Modul. Super-Admins schalten es je Verein ein und aus, anfangs ist es überall aus. Ohne Modul sind Menü, Kacheln, Seiten, Einstellungen und Hilfe verborgen, die Endpunkte antworten mit `404`, und für den Verein wird nichts abgerufen. Ausschalten löscht keine Daten.

**Datenschutzerklärung:** Die Seite des Moduls hat eine eigene, in beiden Sprachen und vor dem ersten Laden der Karte sichtbar verlinkt. Sie nennt, dass der Browser Karten direkt bei den eingestellten Anbietern lädt (Vorgabe OpenFreeMap und Mapterhorn) und diese dabei IP-Adresse und Kartenausschnitt sehen, dass Wetter- und Luftfahrtdaten über den eigenen Server laufen und wie lange Strecken gespeichert bleiben. Den Text prüft der Betreiber.

**Rolle:** `PERMISSION_FLIGHT_PREPARATION_MANAGE` („Flugvorbereitungsadmin“). Administratoren vergeben sie auf der Benutzerseite, solange das Modul an ist; sie haben die Rechte auch selbst. Das Modul benutzen dürfen alle Mitglieder.

**Einstellungen:** eigener Reiter „Flugvorbereitung“, nur für Flugvorbereitungsadmins. Dort stehen alle Schnittstellen des Vereins, keine Adresse ist fest im Code verdrahtet. Die Vorgaben kommen als Startwerte mit dem Modul:

| Schnittstelle | Vorgabe | Schlüssel | Abruf durch |
| --- | --- | --- | --- |
| DWD Open Data | `https://opendata.dwd.de/weather/nwp/v1/m/` | – | Server |
| Open-Meteo | `https://api.open-meteo.com/v1/` | optional | Server |
| METAR und TAF | `https://aviationweather.gov/api/data/` | – | Server |
| openAIP | `https://api.core.openaip.net/api/` | nötig | Server |
| Grundkarte | `https://tiles.openfreemap.org/styles/liberty` | – | Browser |
| Gelände | `https://tiles.mapterhorn.com/tilejson.json` | – | Browser |
| Verweis NOTAM und AIP | DFS AIS-Portal | – | nur Link |

- Je Schnittstelle: Adresse, Schlüssel, ein/aus, „Verbindung prüfen“, „Auf Vorgabe zurücksetzen“ und der letzte erfolgreiche Abruf.
- Schlüssel werden verschlüsselt gespeichert (`SecretCipher#encryptForTenant`), nie zurückgegeben und nicht exportiert. Eine neue Adresse verlangt den Schlüssel neu, damit er nie an einen fremden Server geht.
- **Schutz des Servers:** Der Server ruft Adressen ab, die ein Mitglied eingibt. Deshalb nur `https`, keine internen oder lokalen Adressen (auch nach der Namensauflösung geprüft), keine Weiterleitungen, Grenzen für Zeit und Größe.
- Die Adresse ist einstellbar, das Format nicht: Eine andere Adresse muss dieselbe Schnittstelle sprechen (etwa ein Spiegel oder ein eigener Open-Meteo-Server).

### Trophäen

| Name | Schlüssel | Bedingung | Phase |
| --- | --- | --- | --- |
| Ambitionist | `WIND_TRIANGLE_CALCULATED` | ein gültiges Winddreieck berechnet | 2 |
| Better safe than Außenlandung | `THERMAL_FORECAST_VIEWED` | eine Thermikprognose angesehen | 4 |

Beide gehören zum Modul und zur Kategorie Betrieb. Berechnung und Ansicht laufen im Browser, deshalb meldet die Oberfläche sie wie beim Öffnen der Datenschutzerklärung. „Berechnet“ heißt: selbst eingegebene Werte mit fliegbarem Ergebnis, nicht das vorbelegte Beispiel. „Angesehen“ heißt: Die Thermikkarte wurde mit Daten angezeigt.

### Grundregeln für alle Phasen

- Jede Wetterquelle liegt hinter einem Java-Interface mit gemeinsamem Format: Ort, gültige Zeit, Modelllauf, Größe, Einheit, Quelle.
- Nur öffentlich verfügbare Schnittstellen, keine Bezahldienste.
- Keine DWD-Luftsportberichte abgreifen oder verlinken.
- API-Schlüssel bleiben auf dem Server, nie im Repository.
- Zeiten intern in UTC, Anzeige in Ortszeit und UTC. Höhen als MSL oder AGL beschriften.
- Fehlende oder alte Daten sichtbar kennzeichnen.
- Prüfe vor dem Programmieren jede Schnittstelle an der aktuellen Dokumentation.
- Jede Phase endet mit Tests (JUnit, Vitest), kurzer Dokumentation und offenen Fragen. Dann wartest du auf Freigabe.

### Phase 0: Bestandsaufnahme und Machbarkeit (abgeschlossen)

1. Repository, Hosting, Datenbank, Anmeldung und Deployment analysieren.
2. ICON-D2- und ICON-EU-Dateien aus dem `v1`-Verzeichnis mit netCDF-Java lesen.
3. Übrige Schnittstellen und ihre Bedingungen prüfen.
4. Architektur vorschlagen, offene Entscheidungen sammeln.

**Abnahme:** Ein Java-Test liest Werte an drei bekannten Orten, und der Architekturvorschlag liegt vor. Beides ist erfüllt, siehe [Ergebnis Phase 0](#ergebnis-phase-0).

### Phase 1: Modul, Einstellungen und Karte

1. Modul, Rolle „Flugvorbereitungsadmin“ und Reiter in den Einstellungen mit allen Schnittstellen, Hilfe-Thema in beiden Sprachen.
2. Kartenseite mit MapLibre, OpenFreeMap, Schummerung, Quellenvermerken und der Datenschutzerklärung des Moduls.
3. Täglicher openAIP-Import im Backend: Lufträume, Flugplätze, Meldepunkte.
4. REST-Endpunkte für GeoJSON, Ebenen, Höhenfilter, Suche, Smartphone-Bedienung.

**Abnahme:** Das Modul lässt sich je Verein schalten. Die Datenschutzerklärung ist auf der Seite des Moduls erreichbar. Adressen und Schlüssel lassen sich nur mit der Rolle ändern. Lufträume zeigen Klasse, Unter- und Obergrenze und Datenstand.

### Phase 2: Streckenplanung und Winddreieck

1. Wendepunkte setzen und verschieben, Entfernung und Kurs je Schenkel (WGS84), Ortsmissweisung aus dem World Magnetic Model (im Code, ohne Schnittstelle).
2. Winddreieck als eigenes TypeScript-Modul im Browser mit allen Zeilen des [Formblatts](#formblatt-kursberechnung), als Zeichnung, Tabelle und Ausdruck, Wind zunächst manuell. Auch ohne Karte als Rechner nutzbar.
3. CUP-Import, CUP- und GPX-Export, Speichern von Strecken, Luftraumschnitte mit JTS im Backend.
4. Trophäe „Ambitionist“.

**Abnahme:** Tests für die Prüffälle des Formblatts, Gegen-, Rücken- und Querwind sowie den nicht fliegbaren Fall.

### Phase 3: Wind und Punktprognose

1. Open-Meteo-Adapter mit Zwischenspeicher, Modelle ICON-D2 und ICON-EU.
2. Wind in festen Höhen aus den Druckflächen und ihrer Höhe (`geopotential_height`) interpolieren. Windfahnen, Zeitleiste über 4 Tage, Streckenwind je Schenkel, manuell überschreibbar.
3. METAR und TAF über aviationweather.gov.

**Abnahme:** Jede Anzeige nennt Quelle, Modell und Stand.

### Phase 4: Eigene Thermikkarten

1. Geplanter Java-Job lädt nach jedem Lauf die DWD-Felder, ICON-D2 für die ersten 48 Stunden, ICON-EU danach (nur die Läufe 00, 06, 12 und 18 UTC reichen so weit). ICON-EU ist ab Stunde 78 nur noch dreistündlich, dazwischen interpolieren und kennzeichnen.
2. Dreiecksgitter auf ein regelmäßiges Raster umrechnen, Zuordnung der Zellen einmal berechnen und speichern. Einheiten, Höhenbezug, Vorzeichen und Mittelungszeitraum aus den Metadaten prüfen. `ASHFL_S` ist ein Mittel seit Laufbeginn und nach oben gerichtet **negativ**, die Stundenwerte müssen daraus zurückgerechnet werden.
3. Steigwert aus der konvektiven Geschwindigkeitsskala w\* abzüglich Eigensinken schätzen und als Schätzung kennzeichnen.
4. PNG-Kacheln und Punkt-API in Java erzeugen, alte Läufe löschen, Ausfall melden.
5. Trophäe „Better safe than Außenlandung“.

**Abnahme:** Stichproben stimmen mit den GRIB-Werten überein. Ein Vergleich mit IGC-Flügen an mindestens 10 Flugtagen steht vor jeder Aussage zur Verlässlichkeit.

### Phase 5: Zeitplanung und Betrieb

1. Zeitplan je Schenkel (mit mittlerem Steigen), Briefing als PDF mit Karte, Formblatt, Quellen, Modelllauf und Abrufzeit.
2. Überwachung des Datenimports, Lasttest, Datenschutzerklärung des Moduls abschließend prüfen, Quellenseite.

**Abnahme:** Test mit mindestens drei Segelfliegern auf dem Smartphone.

## Ergebnis Phase 0

Geprüft am 29.12.2026.

### Machbarkeit

netCDF-Java 5.11.1 liest ICON-D2 und ICON-EU auf dem Dreiecksgitter (Vorlage 3.101) mit CCSDS-Kompression (5.42). ecCodes oder andere Werkzeuge sind nicht nötig.

| Prüfung | Ergebnis |
| --- | --- |
| Gitter | ICON-D2 542.040 Zellen, ICON-EU 768.608 Zellen |
| Zeit je Feld | rund 10 ms |
| Geländehöhe in Frankfurt, Hamburg und München | innerhalb von 15 m der veröffentlichten Platzhöhen, beide Modelle |
| Temperatur gegen Open-Meteo, Raum Langenselbold | ICON-D2 8,3 °C gegen 8,5 °C, ICON-EU 8,4 °C gegen 8,1 °C |
| Produktionsimage `eclipse-temurin:25-jre` | funktioniert, auch aus dem fertigen Jar und als Benutzer ohne Root-Rechte |
| Größe | rund 17 MB zusätzliche Bibliotheken |

Tests: `IconGribReaderUnitTest` läuft in jedem Testlauf mit drei Originaldateien, `DwdOpenDataTest` prüft beide Modelle am Server des DWD (`./mvnw test -Pdwd`).

Zu beachten: Die Bibliothek kommt aus dem Repository von Unidata, nicht aus Maven Central, das beim Bauen erreichbar sein muss. Java 25 warnt beim Laden der nativen Bibliothek. Vor Phase 4 gehört `--enable-native-access=ALL-UNNAMED` in den Startbefehl des Containers.

### Bestand

| Frage | Antwort |
| --- | --- |
| Technik | Spring Boot 4.2 mit Java 25 und Maven, Nuxt 4 als statische Oberfläche hinter nginx |
| Betrieb | drei Container (PostgreSQL 17, API, nginx) auf einem Server, Bau mit Podman |
| Anmeldung | vorhanden, je Verein; das Modul ist nur angemeldet erreichbar |
| Dateien | die API hat nur ein Volume für Logs, für Rasterdaten kommt eines hinzu |
| Mehrere Vereine | strikt getrennt, auch in der Datenbank |

### Abweichungen vom ursprünglichen Plan

- **Stündlich über vier Tage geht nicht durchgehend.** ICON-D2 reicht 48 Stunden, ICON-EU ist bis Stunde 78 stündlich, danach bis 120 dreistündlich. Der vierte Tag ist damit meist nur dreistündlich.
- **Wolkenbasis:** ICON-EU liefert andere Felder als ICON-D2. An Tag 3 und 4 ist die Basis deshalb nicht direkt vergleichbar.
- **Open-Meteo** liefert für die ICON-Modelle keine Grenzschichthöhe. Thermikkarten brauchen also die DWD-Felder.
- **Höhenbezug:** `HTOP_DC` ist über MSL, `MH` über Grund.

### Bedingungen der Quellen

| Quelle | Bedingung |
| --- | --- |
| DWD | CC BY 4.0. Quellenvermerk, bei bearbeiteten Daten „Datenbasis: Deutscher Wetterdienst“ mit Hinweis auf die Änderung |
| Open-Meteo | CC BY 4.0. Kostenlos nur nichtkommerziell: Seiten ohne Abonnement und Werbung. Höchstens 600 Abfragen je Minute, 5.000 je Stunde, 10.000 je Tag |
| aviationweather.gov | höchstens 100 Abfragen je Minute, eigener User-Agent, kein Zugriff aus dem Browser |
| openAIP | CC BY-NC 4.0, Link auf openAIP, Abfragen begrenzt, Zwischenspeichern erwünscht |
| OpenFreeMap | ohne Grenze und Schlüssel, Quellenvermerk, keine Zusage zur Verfügbarkeit |
| Mapterhorn | Quellenvermerk; für die öffentlichen Kacheln fand sich keine Nutzungsregel. Die deutschen Höhendaten stehen unter der Datenlizenz Deutschland |

Die Grenzen von Open-Meteo gelten je IP-Adresse und Anwendung, also für alle Vereine der Installation zusammen.

### Architekturvorschlag

1. **Alles in der bestehenden Anwendung**, kein zusätzlicher Dienst.
2. **DWD-Daten einmal je Installation.** Sie sind für alle Vereine gleich. Der Job lädt je eingestellter Adresse einmal, sobald mindestens ein Verein das Modul nutzt, und legt die Raster in einem gemeinsamen Verzeichnis ab.
3. **openAIP-Daten je Verein**, geladen mit dem Schlüssel des Vereins und getrennt wie alle Vereinsdaten.
4. **Open-Meteo, METAR und TAF** laufen über einen Zwischenspeicher der Installation, damit die Grenzen eingehalten werden.
5. **Strecken** gehören dem Mitglied und verschwinden mit seinem Konto.
6. **Ortsmissweisung** aus dem World Magnetic Model im Code. Die Ausgabe 2025 gilt bis Ende 2029.

**Datenmenge, geschätzt:** etwa 300 MB je ICON-D2-Lauf und 350 MB je ICON-EU-Lauf, wenn nur die Stunden von 5 bis 19 UTC geladen werden. Mit allen nutzbaren Läufen sind das rund 4 GB Download am Tag. Dauerhaft bleiben nur die umgerechneten Raster der letzten Läufe.

## Ergebnis Phase 1

Umgesetzt am 29.12.2026: Modul, Recht, Einstellungen, Karte, Datenschutzseite, openAIP-Import, Suche, Ebenen und Hilfe. Einzelheiten stehen in der `CLAUDE.md` unter „Flight preparation“.

- **Zustimmung vor der Karte:** Die Seite lädt erst nach einem Klick auf „Karte laden“ etwas von OpenFreeMap und Mapterhorn. Das Gerät merkt sich die Zustimmung je Anbieter, auf der Datenschutzseite lässt sie sich zurücknehmen.
- **Import:** täglich um 04:20 Uhr und sofort nach dem Speichern eines Schlüssels. Schlägt eine Seite fehl, bleiben die alten Daten vollständig stehen. Nach sieben Tagen ohne neue Daten warnt die Karte.
- **Anfangs ausgeblendet** sind Klasse E und Informationsgebiete (FIR, FIS), weil sie fast überall liegen.
- **Wetterschnittstellen** lassen sich schon eintragen und prüfen, abgerufen wird dort noch nichts.
- **Datenexport:** Die Luftfahrtdaten sind nicht enthalten, sie lassen sich jederzeit neu laden.

Vor dem Einsatz offen:

1. Import mit einem echten openAIP-Schlüssel. Bisher ist er nur mit nachgebildeten Antworten getestet.
2. Prüfung der Datenschutzseite durch den Betreiber.

## Ergebnis Phase 2

Umgesetzt am 29.12.2026: Strecken auf der Karte, Kursberechnung nach dem Formblatt mit Zeichnung und Ausdruck, Luftraumprüfung, gespeicherte und geteilte Strecken, CUP und GPX, Flugzeuge des Vereins, Trophäe und Hilfe. Einzelheiten stehen in der `CLAUDE.md` unter „Flight preparation“.

- **Kurs eines Schenkels** ist der Kurs in seiner Mitte, wie man ihn auf der Karte misst. Missweisung und Kurs gelten damit für denselben Punkt.
- **Missweisung:** World Magnetic Model 2025, gegen alle amtlichen Testwerte geprüft. Es gilt bis Ende 2029, danach verlangt der Rechner eine Eingabe, bis das neue Modell eingebaut ist.
- **Luftraumprüfung** mit 2 km Abstand zur Seite und 300 m in der Höhe, bei gleichbleibender Flughöhe. Klasse E, Informationsgebiete und alles darüber oder darunter blendet ein Schalter ein.
- **Private Strecken** sieht nur das Mitglied: nicht die Administratoren, nicht beim Arbeiten als Verein, nicht im Datenexport. Endet die Mitgliedschaft, werden sie gelöscht, geteilte bleiben.
- **Dateien** (CUP, GPX) verarbeitet nur der Browser.
- **Flugzeuge** haben eine eigene Liste, weil das Modul auch ohne die Wartung funktioniert. Muster und Kennzeichen lassen sich von dort übernehmen. Strecken speichern eine Kopie der Werte.
- **Ausdruck** über den Druckdialog des Browsers. Eine Linie von 5 cm zeigt, ob der Maßstab stimmt.

## Ergebnis Phase 3

Umgesetzt am 30.12.2026: Zeitleiste und Windfahnen auf der Karte, Wetter an einer Stelle mit Basishöhe, Temperaturprofil und Tagesverlauf, METAR und TAF, Wind je Schenkel aus der Vorhersage und Hilfe. Jede Anzeige nennt Quelle, Modell, Modelllauf und Gültigkeit. Einzelheiten stehen in der `CLAUDE.md` unter „Flight preparation“.

- **Modelle:** ICON-D2 für die ersten 48 Stunden, danach ICON-EU, am letzten Tag dreistündlich. Das Mitglied kann ein Modell fest wählen.
- **Wind in fester Höhe** rechnet der Server aus den Druckflächen und ihrer Höhe. Unter dem Gelände gibt es keinen Wert.
- **Streckenwind:** Mittel entlang des Schenkels in der Flughöhe zu der Zeit, zu der er etwa geflogen wird. Eigene Eingaben gehen vor, die Vorhersage wird nicht mit der Strecke gespeichert.
- **QNH** kommt aus dem nächsten METAR, aber nur für Flüge innerhalb von zwei Stunden.
- **Abfragen:** Open-Meteo begrenzt je IP-Adresse, deshalb teilen sich alle Vereine Zwischenspeicher und Kontingent. Ist es verbraucht, sagt die Seite das.
- **Datenschutz:** Open-Meteo erfährt nur gerundete Koordinaten von unserem Server, METAR und TAF werden immer für das ganze Gebiet geladen.
- **Sichtweite** liefert der DWD seit dem 30.11.2026 nicht mehr, sie fehlt in der Punktprognose.

## Ergebnis Phase 4

Umgesetzt am 30.12.2026: fünf Thermikkarten (Steigwert, Arbeitshöhe, Wolkenbasis, Bewölkung, Überentwicklung) in der Zeitleiste der Karte, Thermik an einer Stelle mit Tagesverlauf, Hilfe und Trophäe. Einzelheiten stehen in der `CLAUDE.md` unter „Flight preparation“.

**Abnahme:**

- Stichproben für ICON-D2 (Stunde 12), ICON-EU (Stunde 37) und eine gemittelte Stunde (85) stimmen an drei Orten mit den GRIB-Werten überein (`ThermalIngestLiveTest`, `-Pdwd`).
- **Offen:** der Vergleich mit IGC-Flügen (Frage 11). Bis dahin sind alle Werte als Schätzung gekennzeichnet, über ihre Verlässlichkeit steht nirgends eine Aussage.

**Rechnung:** Steigwert = w\* aus Wärmestrom (`ASHFL_S`, auf Stunden zurückgerechnet) und Höhe der Thermik (`HTOP_DC` minus Gelände), abzüglich 1,0 m/s Eigensinken. Die Wolkenbasis kommt aus dem Modell, sofern sie zur Thermik passt, sonst aus der Faustformel. Quellwolken ohne nutzbare Thermik werden ebenfalls angezeigt. Liegt diese über der Thermik, ist es Blauthermik.

**Selbst gewählte Annahmen**, mit Flugdaten zu prüfen: Eigensinken 1,0 m/s, Schauer ab CAPE 100 J/kg (Hemmung höchstens 50 J/kg) oder ab 0,1 mm Niederschlag je Stunde, Gewitter ab CAPE 500 J/kg, Abschirmung ab mehr als 62,5 % tiefer Bewölkung.

**Bewölkung:** Die Karte zeigt alle Wolken. Die Farbe ist der Steigwert von grau (kein Steigen) bis dunkelbraun (ab 3 m/s), die Deckkraft die Bedeckung (Vorgabe vom 30.12.2026).

**Aufwand:** etwa 3 GB Download am Tag, bis 2,5 GB Platz. Ein ICON-D2-Lauf braucht rund 80 Sekunden. Karten gibt es von 5 bis 19 Uhr UTC, zwei Läufe je Modell bleiben liegen. Vergangene Stunden löscht der Server alle zehn Minuten, auch wenn der DWD ausfällt.

**Abweichungen vom Plan:**

- `MH` wird nicht geladen: Es kommt 15 bis 45 Minuten später und stimmt bei kräftiger Heizung mit `HTOP_DC` überein. `HTOP_SC` und `HTOP_CON` werden nicht gebraucht.
- `HBAS_CON` (ICON-EU) enthält auch Konvektion in großer Höhe und zählt nur bis 300 m über der Thermik.
- Die Zuordnung der Gitterzellen bleibt im Arbeitsspeicher statt in einer Datei. Sie ist nach einem Neustart in Sekunden neu berechnet.
- Die Thermikkarten folgen immer ICON-D2, dann ICON-EU. Die Modellwahl gilt nur für den Wind.

## Ergebnis Phase 5

Umgesetzt am 30.12.2026: Zeitplan je Schenkel, Flugbriefing (Druck und PDF), Überwachung der Datenquellen, Quellenseite, Lasttest und die ergänzte Datenschutzseite. Einzelheiten stehen in der `CLAUDE.md` unter „Flight preparation“.

**Abnahme offen:** der Test mit mindestens drei Segelfliegern auf dem Smartphone, siehe [Ablauf](#ablauf-des-tests-auf-dem-smartphone).

**Zeitplan:** Mit einem Steigen rechnet er die Zeit fürs Kreisen ein, der Wind versetzt dabei. Das Eigensinken folgt aus Gleitzahl und Geschwindigkeit des besten Gleitens (Widerstand aus einem Teil mit v² und einem mit 1/v²). Start, Endanflug und Umwege fehlen. Die Flugdauer im Formblatt bleibt ohne Kreisen und passt damit zur Handrechnung. Der Zeitplan warnt, wenn die nutzbare Thermik vor der Ankunft endet, beim Abflug noch fehlt oder ausbleibt.

**Briefing:** Es entsteht als Druckansicht im Browser und wird dort als PDF gespeichert, nicht auf dem Server. Der Server darf die Grundkarte nicht laden, und so verlässt die Strecke für das PDF das Gerät nicht.

**Überwachung:** Fällt eine Quelle aus, steht das mit Grund und Beginn in den Einstellungen. Nach 20 Stunden gibt es einmal eine Meldung an Flugvorbereitungs-Admins und Administratoren (Glocke und WhatsApp), die verschwindet, sobald wieder Daten kommen. Zu wenig Speicherplatz (unter 2 GB) meldet der Server genauso.

**Lasttest** (`FlightPreparationLoadPostgresTest`, `-Ppostgres`, Wetterquellen simuliert): 100 Mitglieder gleichzeitig mit zusammen 2.800 Abfragen und den 10 Datenbankverbindungen des Betriebs. Der erste Lauf blieb stecken, weil Abfragen zwei Verbindungen zugleich hielten. Das ist behoben, er dauert jetzt etwa 13 Sekunden ohne Fehler. Am langsamsten ist die Windkarte: 95 % der Antworten kommen in höchstens 3,5 Sekunden.

**Nachtrag Flugzeuge** (Vorgabe vom 30.12.2026): Die Kursberechnung bietet alle Vereinsflugzeuge an. Leistungsdaten, Deviationstabelle und abweichende Werte mit Wasserballast erfassen Flugvorbereitungs-, Wartungs- und Betriebsadmins am Flugzeug. Weitere Flugzeuge und die freie Eingabe bleiben. Der Hinweis auf lange Schenkel ist entfernt.

### Ablauf des Tests auf dem Smartphone

Jede Person nimmt ihr eigenes Gerät, möglichst Android und iPhone gemischt, etwa 20 Minuten.

1. Anmelden, Flugvorbereitung öffnen, Karte laden, den Heimatplatz suchen und die Lufträume darüber ansehen.
2. Eine bekannte Strecke mit drei Wegpunkten setzen, einen Punkt verschieben und Flughöhen eintragen.
3. Windfahnen und Thermikkarte für morgen Nachmittag ansehen, dazu das Wetter an einer Stelle.
4. In der Kursberechnung ein Flugzeug wählen, Abflug und Steigen setzen und den Zeitplan lesen.
5. Kurs, Kompasskurs und Flugzeit eines Schenkels von Hand nachrechnen und vergleichen.
6. Das Briefing als PDF speichern und die Karte darin prüfen.

Zu notieren: Gerät und Browser, wo jemand nicht weiterkam, was falsch oder missverständlich wirkte, was fehlte.

## Entscheidungen

Getroffen am 29.12.2026. Die Nummern sind die der ursprünglichen Fragenliste.

| Nr. | Frage | Entscheidung |
| --- | --- | --- |
| 1 | Zahlen Vereine für die Anwendung? | Derzeit nein, perspektivisch ja. Gebaut wird für die nichtkommerzielle Nutzung. |
| 2 | Wer legt das openAIP-Konto an? | Ein Konto je Verein, den Schlüssel trägt der Flugvorbereitungsadmin ein |
| 3 | Gelten Adressen und Schlüssel je Verein? | Ja, wie alle Einstellungen; DWD-Daten werden trotzdem nur einmal geladen (Vorschlag, mit Phase 1 umgesetzt) |
| 4 | Dürfen interne Adressen eingetragen werden? | Nein, nur öffentliche Adressen mit `https` |
| 5 | Welches Gebiet? | Deutschland und angrenzende Länder, im Rahmen von ICON-D2 (Vorschlag, mit Phase 1 umgesetzt) |
| 6 | Darf der Browser Karten direkt bei OpenFreeMap und Mapterhorn laden? | Ja, mit einer Datenschutzerklärung auf der Seite des Moduls |
| 7 | Soll das Modul auch am Kiosk-Tablet laufen? | Vorerst nein (Vorschlag, mit Phase 1 umgesetzt) |
| 8 | Sehen andere Mitglieder gespeicherte Strecken? | Privat, einzeln für den Verein freigebbar |
| 9 | Woher kommen Deviationstabelle, Geschwindigkeiten und Gleitzahl? | Vom Flugvorbereitungsadmin je Flugzeug gepflegt, im Rechner überschreibbar |
| 10 | Darf der Server etwa 4 GB am Tag laden? | Ja, 10 GB Platz einplanen, bei Bedarf weniger Läufe laden (30.12.2026) |

**Vor der ersten Freischaltung für einen zweiten Verein** sind mindestens openAIP (CC BY-NC 4.0) und Open-Meteo (kostenlos nur nichtkommerziell) zu klären, dazu die Bedingungen der Kacheln von Mapterhorn.

## Offene Entscheidungen

Ohne andere Ansage gilt der Vorschlag.

| Nr. | Frage | Vorschlag | Nötig vor |
| --- | --- | --- | --- |
| 11 | Wer liefert IGC-Flüge von mindestens 10 Flugtagen? Am 30.12.2026 liegen noch keine vor. | Streckenflieger des Vereins, mit Einwilligung | jeder Aussage zur Verlässlichkeit der Steigwerte |

**Bereits geklärt:** Bauweise und Betrieb der bestehenden Seite (siehe [Bestand](#bestand)). Strecken speichern geht nur mit Anmeldung, weil die ganze Anwendung sie verlangt.

Die Seite ist ein Planungshilfsmittel und ersetzt weder das amtliche Flugwetterbriefing noch AIP und NOTAM. Dieser Hinweis gehört sichtbar in die Oberfläche und in jeden PDF-Ausdruck. Eine rechtliche Prüfung der Lizenzen und Haftung ist damit nicht erfolgt.
