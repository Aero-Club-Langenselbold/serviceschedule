package de.ct.manager.schedule.flightprep.ingest;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;

/** Where the fields of the weather models come from. */
public interface ModelSource {

    /** The runs there are, newest first; the newest one may still be arriving. */
    List<Instant> runs(String address, WeatherModel model) throws InterfaceException;

    /** The hours of the run a field is there for already. */
    Set<Integer> leads(String address, WeatherModel model, Instant run, ModelField field) throws InterfaceException;

    /** Exactly this field: another one, another time or another unit is an {@code INVALID} answer. */
    IconField load(String address, WeatherModel model, Instant run, ModelField field, int lead) throws InterfaceException;
}
