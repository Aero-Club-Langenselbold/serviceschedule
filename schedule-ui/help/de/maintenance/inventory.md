---
title: Inventar
summary: Verbrauchsstoffe und Ersatzteile mit Bestand, Lagerort und Lieferant.
section: maintenance
order: 6
audience: member
modules: INVENTORY
---
![Das Inventar](inventory.png)

## Artikel finden {#find}

Wechsle zwischen Verbrauchsstoffen und Ersatzteilen, suche nach Name oder Lagerort und filtere nach Geräteart oder Muster. {{t:maintenance.inventory.shortOnly}} zeigt, was nachbestellt werden muss.

Artikel werden nach Stückzahl geführt oder, wo Zählen nicht lohnt, nach Füllstand: genug, fast leer, leer.

## Wareneingang {#receipt}

Ist neue Ware da, tippe beim Artikel auf {{t:maintenance.inventory.receipt}} und gib die gelieferte Menge ein, nicht den neuen Bestand. Bei mehreren Lagerorten wählst du, wo sie eingelagert wird. Bei Füllständen wählst du den Stand nach der Lieferung.

## Entnehmen {#consume}

Eine Entnahme buchst du nicht hier, sondern dort, wo das Material gebraucht wird: in der [Aufgabe](help:maintenance/board#material), am [Mangel](help:maintenance/defects#work), im [Logbuch](help:maintenance/logbook#create) oder beim Vorfall im [Windenbuch](help:operations/winch#incident). So bleibt nachvollziehbar, wofür es war.

## Verlauf {#history}

Der Verlauf eines Artikels zeigt jede Veränderung mit Datum und Person. Bei Entnahmen steht die Menge, bei Zählungen und Wareneingängen der neue Bestand mit der Differenz.

## Artikel anlegen und bearbeiten {#item}

Das machen Wartungs-Admins mit {{t:maintenance.inventory.add}}.

- **Passt für:** Ersatzteile gehören zu einer Geräteart (Flugzeug, Fahrzeug, sonstiges Gerät) und, wenn nötig, zu bestimmten Mustern. Nur passende Teile lassen sich später bei einem Flugzeug eintragen. Verbrauchsstoffe ohne Geräteart passen überall.
- {{t:maintenance.inventory.locations}}: Jeder Lagerort hat seinen eigenen Bestand. Entnommen wird zuerst am ersten Lagerort, an dem etwas liegt.
- {{t:maintenance.inventory.minQuantity}}: Liegt der Bestand darunter, gilt der Artikel als knapp.
- {{t:maintenance.inventory.masterData}}: Lieferant, Telefon, Website, Artikelnummer und Preis für die nächste Bestellung. Alle Mitglieder sehen diese Angaben.
- {{t:maintenance.inventory.photo.title}}: Ein Foto des Artikels. Es erscheint klein in der Inventarliste und überall, wo Material ausgewählt wird (Aufgabe, Mangel, Logbuch, Windenbuch), damit der richtige Artikel leichter zu erkennen ist. Ein Tipp auf das kleine Foto in der Liste zeigt es groß. Hochgeladen wird es mit {{t:common.save}}.

{{t:maintenance.inventory.duplicate}} übernimmt alles bis auf den Bestand, der bei 0 beginnt; auch das Foto wird übernommen.

## Verbundmaterial {#compound}

Manche Teile funktionieren nur zusammen, zum Beispiel eine Mutter und die passende Schraube. Verbinde sie im Formular eines der beiden Artikel, die Verbindung gilt für beide. Werden im Windenbuch Teile verschiedener Verbünde gemischt, warnt die Anwendung.

Die Verbindung gilt nicht über Ecken: Passt A zu B und B zu C, musst du A und C eigens verbinden.
