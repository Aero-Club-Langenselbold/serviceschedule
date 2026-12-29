package de.ct.manager.schedule.flightprep;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;

import org.springframework.stereotype.Component;

import ucar.nc2.grib.grib2.Grib2Record;
import ucar.nc2.grib.grib2.Grib2RecordScanner;
import ucar.unidata.io.RandomAccessFile;

/** Reads the GRIB2 files of the DWD: one field per file, triangular grid (template 3.101), CCSDS compression (5.42). */
@Component
public class IconGribReader {

    private static final int TRIANGULAR_GRID = 101;

    /** Fails with an {@link IOException} for anything but a file with a field on the triangular grid. */
    public IconField read(Path file) throws IOException {
        try (RandomAccessFile input = new RandomAccessFile(file.toString(), "r")) {
            Grib2RecordScanner records = new Grib2RecordScanner(input);
            if (!records.hasNext()) {
                throw new IOException("No GRIB2 field in " + file.getFileName());
            }
            Grib2Record field = records.next();
            int grid = field.getGDSsection().getGDSTemplateNumber();
            if (grid != TRIANGULAR_GRID) {
                throw new IOException("Unexpected grid 3." + grid + " in " + file.getFileName());
            }
            float[] values = field.readData(input);
            if (values == null || values.length != field.getGDSsection().getNumberPoints()) {
                throw new IOException("Incomplete field in " + file.getFileName());
            }
            return new IconField(Instant.ofEpochMilli(field.getReferenceDate().getMillis()), values);
        }
    }
}
