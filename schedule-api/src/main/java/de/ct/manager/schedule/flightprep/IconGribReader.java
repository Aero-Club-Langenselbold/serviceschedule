package de.ct.manager.schedule.flightprep;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import ucar.nc2.grib.grib2.Grib2Pds;
import ucar.nc2.grib.grib2.Grib2Record;
import ucar.nc2.grib.grib2.Grib2RecordScanner;
import ucar.unidata.io.InMemoryRandomAccessFile;
import ucar.unidata.io.RandomAccessFile;

/** Reads the GRIB2 files of the DWD: one field per file, triangular grid (template 3.101), CCSDS compression (5.42). */
@Component
public class IconGribReader {

    private static final int TRIANGULAR_GRID = 101;

    public IconField read(Path file) throws IOException {
        return read(file.getFileName().toString(), Files.readAllBytes(file));
    }

    /** Fails with an {@link IOException} for anything but a file with a field on the triangular grid. */
    public IconField read(String name, byte[] content) throws IOException {
        try (RandomAccessFile input = new InMemoryRandomAccessFile(name, content)) {
            Grib2RecordScanner records = new Grib2RecordScanner(input);
            if (!records.hasNext()) {
                throw new IOException("No GRIB2 field in " + name);
            }
            Grib2Record field = records.next();
            int grid = field.getGDSsection().getGDSTemplateNumber();
            if (grid != TRIANGULAR_GRID) {
                throw new IOException("Unexpected grid 3." + grid + " in " + name);
            }
            float[] values = field.readData(input);
            if (values == null || values.length != field.getGDSsection().getNumberPoints()) {
                throw new IOException("Incomplete field in " + name);
            }
            Grib2Pds product = field.getPDS();
            Instant run = Instant.ofEpochMilli(field.getReferenceDate().getMillis());
            Instant start = run.plus(duration(product.getTimeUnit(), product.getForecastTime(), name));
            Duration period = Duration.ZERO;
            if (product instanceof Grib2Pds.PdsInterval interval) {
                if (interval.getTimeIntervals().length != 1) {
                    throw new IOException("Several periods in " + name);
                }
                Grib2Pds.TimeInterval range = interval.getTimeIntervals()[0];
                period = duration(range.timeRangeUnit, range.timeRangeLength, name);
            }
            return new IconField(field.getDiscipline() + "." + product.getParameterCategory() + "." + product.getParameterNumber(), run, start.plus(period), period, values);
        } catch (RuntimeException e) {
            // the library fails this way for cut off files
            throw new IOException("Unreadable: " + name, e);
        }
    }

    /** Units of code table 4.4. */
    private static Duration duration(int unit, int length, String name) throws IOException {
        return switch (unit) {
            case 0 -> Duration.ofMinutes(length);
            case 1 -> Duration.ofHours(length);
            default -> throw new IOException("Unexpected unit of time " + unit + " in " + name);
        };
    }
}
