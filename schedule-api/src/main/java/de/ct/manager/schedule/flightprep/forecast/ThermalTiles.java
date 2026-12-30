package de.ct.manager.schedule.flightprep.forecast;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import de.ct.manager.schedule.flightprep.forecast.ThermalLayer.Density;
import de.ct.manager.schedule.flightprep.forecast.ThermalLayer.Step;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;

/** Draws the grids as PNG tiles in Web Mercator, transparent where there is nothing to show. */
final class ThermalTiles {

    static final int SIZE = 512;
    /** Finer than the grids already, the map enlarges these further. */
    static final int MAX_ZOOM = 7;

    private ThermalTiles() {
    }

    /** {@code second}: the grid of {@link ThermalLayer#second()}, if it has one. */
    static byte[] draw(ThermalLayer layer, RegularGrid grid, short[] values, short[] second, int zoom, int x, int y) {
        List<Step> steps = new ArrayList<>(layer.steps());
        if (layer.blue() != null) {
            steps.add(layer.blue());
        }
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_BYTE_INDEXED, colors(steps, layer.densities()));
        WritableRaster pixels = image.getRaster();
        double tiles = 1 << zoom;
        int[] line = new int[SIZE];
        for (int row = 0; row < SIZE; row++) {
            double latitude = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * (y + (row + 0.5) / SIZE) / tiles))));
            for (int column = 0; column < SIZE; column++) {
                double longitude = (x + (column + 0.5) / SIZE) / tiles * 360 - 180;
                line[column] = color(layer, grid, values, second, longitude, latitude);
            }
            pixels.setPixels(0, row, SIZE, 1, line);
        }
        try {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            ImageIO.write(image, "png", result);
            return result.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Every step, one density after the other. */
    private static IndexColorModel colors(List<Step> steps, List<Density> densities) {
        double[] opacities = densities.isEmpty() ? new double[] { 1 } : densities.stream().mapToDouble(Density::opacity).toArray();
        int[] argb = new int[steps.size() * opacities.length + 1];
        for (int index = 0; index < argb.length - 1; index++) {
            argb[index + 1] = (int) Math.round(opacities[index / steps.size()] * 255) << 24 | steps.get(index % steps.size()).rgb();
        }
        return new IndexColorModel(8, argb.length, argb, 0, true, 0, java.awt.image.DataBuffer.TYPE_BYTE);
    }

    /** Index in {@link #colors}, 0 = transparent. */
    private static int color(ThermalLayer layer, RegularGrid grid, short[] values, short[] second, double longitude, double latitude) {
        int cell = grid.cellAt(longitude, latitude);
        if (cell < 0) {
            return 0;
        }
        double value = layer.value().decode(values[cell]);
        if (Double.isNaN(value)) {
            return layer.blue() != null && second[cell] == CloudSource.BLUE.ordinal() ? layer.steps().size() + 1 : 0;
        }
        if (!layer.isSmooth()) {
            // the codes are ordinals, 0 = nothing
            return (int) value;
        }
        double shown = around(layer.value(), grid, values, cell, longitude, latitude);
        if (layer.densities().isEmpty()) {
            return index(layer.steps(), shown);
        }
        int density = (int) layer.densities().stream().filter(step -> shown >= step.from()).count();
        if (density == 0) {
            return 0;
        }
        // the first colour is the one without climb
        double climb = around(layer.second(), grid, second, cell, longitude, latitude);
        return (density - 1) * layer.steps().size() + 1 + index(layer.steps().subList(1, layer.steps().size()), climb);
    }

    /** Smooth where that is possible, else the value of the cell. */
    private static double around(ThermalValue kind, RegularGrid grid, short[] values, int cell, double longitude, double latitude) {
        double smooth = smooth(kind, grid, values, longitude, latitude);
        return Double.isNaN(smooth) ? kind.decode(values[cell]) : smooth;
    }

    static int index(List<Step> steps, double value) {
        int index = 0;
        while (index < steps.size() && value >= steps.get(index).from()) {
            index++;
        }
        return index;
    }

    /** Bilinear between the four centres around; {@code NaN} when one of them has no value. */
    private static double smooth(ThermalValue kind, RegularGrid grid, short[] values, double longitude, double latitude) {
        double column = (longitude - grid.west()) / grid.step();
        double row = (latitude - grid.south()) / grid.step();
        int left = (int) Math.floor(column);
        int below = (int) Math.floor(row);
        if (left < 0 || below < 0 || left + 1 >= grid.columns() || below + 1 >= grid.rows()) {
            return Double.NaN;
        }
        int corner = below * grid.columns() + left;
        double right = column - left;
        double up = row - below;
        return (kind.decode(values[corner]) * (1 - right) + kind.decode(values[corner + 1]) * right) * (1 - up)
                + (kind.decode(values[corner + grid.columns()]) * (1 - right) + kind.decode(values[corner + grid.columns() + 1]) * right) * up;
    }
}
