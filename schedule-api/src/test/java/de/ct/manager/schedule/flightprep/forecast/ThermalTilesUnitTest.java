package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;

class ThermalTilesUnitTest {

    private static final RegularGrid GRID = RegularGrid.of(WeatherModel.ICON_EU);
    /** The tile of zoom 7 from 8.4375 to 11.25 east and from 48.92 to 50.74 north. */
    private static final int ZOOM = 7;
    private static final int X = 67;
    private static final int Y = 43;

    private static short[] filled(ThermalValue value, double number) {
        short[] grid = new short[GRID.size()];
        Arrays.fill(grid, value.encode(number));
        return grid;
    }

    private static BufferedImage draw(ThermalLayer layer, short[] values, short[] sources, int x, int y) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(ThermalTiles.draw(layer, GRID, values, sources, ZOOM, x, y)));
        assertThat(image.getWidth()).isEqualTo(512);
        assertThat(image.getHeight()).isEqualTo(512);
        return image;
    }

    /** The pixel a place lies on. */
    private static int colorAt(BufferedImage image, double longitude, double latitude) {
        double tiles = 1 << ZOOM;
        double x = (longitude + 180) / 360 * tiles - X;
        double y = (1 - Math.log(Math.tan(Math.PI / 4 + Math.toRadians(latitude) / 2)) / Math.PI) / 2 * tiles - Y;
        return image.getRGB((int) (x * 512), (int) (y * 512));
    }

    @Test
    void testColoursLieWhereTheValuesAre() throws IOException {
        short[] climb = filled(ThermalValue.CLIMB, 0);
        // the club lies at 9.06 east and 50.18 north
        int cell = GRID.cellAt(9.06, 50.18);
        for (int row = -1; row <= 1; row++) {
            for (int column = -1; column <= 1; column++) {
                climb[cell + row * GRID.columns() + column] = ThermalValue.CLIMB.encode(1.7);
            }
        }
        BufferedImage image = draw(ThermalLayer.CLIMB, climb, null, X, Y);
        assertThat(colorAt(image, 9.06, 50.18)).isEqualTo(0xFFD96420);
        assertThat(colorAt(image, 9.4, 50.18) >>> 24).isZero();
        assertThat(colorAt(image, 9.06, 49.9) >>> 24).isZero();
    }

    @Test
    void testSteps() {
        assertThat(ThermalTiles.index(ThermalLayer.CLIMB.steps(), 0)).isZero();
        assertThat(ThermalTiles.index(ThermalLayer.CLIMB.steps(), 0.49)).isEqualTo(1);
        assertThat(ThermalTiles.index(ThermalLayer.CLIMB.steps(), 0.5)).isEqualTo(2);
        assertThat(ThermalTiles.index(ThermalLayer.CLIMB.steps(), 9)).isEqualTo(6);
    }

    @Test
    void testBlueThermalsHaveAColourOfTheirOwn() throws IOException {
        short[] base = filled(ThermalValue.CLOUD_BASE, Double.NaN);
        short[] sources = filled(ThermalValue.CLOUD_SOURCE, CloudSource.NONE.ordinal());
        sources[GRID.cellAt(9.06, 50.18)] = (short) CloudSource.BLUE.ordinal();
        BufferedImage image = draw(ThermalLayer.CLOUD_BASE, base, sources, X, Y);
        assertThat(colorAt(image, 9.06, 50.18)).isEqualTo(0xFFF2A600);
        assertThat(colorAt(image, 9.4, 50.18) >>> 24).isZero();
        assertThat(colorAt(draw(ThermalLayer.CLOUD_BASE, filled(ThermalValue.CLOUD_BASE, 1600), sources, X, Y), 9.4, 50.18)).isEqualTo(0xFF9F89EC);
    }

    @Test
    void testCloudsHaveTheColourOfTheClimbAndTheStrengthOfTheCover() throws IOException {
        short[] climb = filled(ThermalValue.CLIMB, 0);
        BufferedImage grey = draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 100), climb, X, Y);
        assertThat(colorAt(grey, 9.06, 50.18)).isEqualTo(0xFF8A94A6);
        assertThat(colorAt(draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 20), climb, X, Y), 9.06, 50.18)).isEqualTo(0x998A94A6);
        assertThat(colorAt(draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 70), filled(ThermalValue.CLIMB, 1.7), X, Y), 9.06, 50.18)).isEqualTo(0xE6D96420);
        assertThat(colorAt(draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 100), filled(ThermalValue.CLIMB, 5), X, Y), 9.06, 50.18)).isEqualTo(0xFF74290A);
        // thermals without clouds are on the other maps
        assertThat(colorAt(draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 5), filled(ThermalValue.CLIMB, 5), X, Y), 9.06, 50.18) >>> 24).isZero();
    }

    @Test
    void testHintsAreNotMixed() throws IOException {
        short[] hints = filled(ThermalValue.HINT, ThermalHint.NONE.ordinal());
        hints[GRID.cellAt(9.06, 50.18)] = (short) ThermalHint.THUNDERSTORMS.ordinal();
        BufferedImage image = draw(ThermalLayer.HINTS, hints, null, X, Y);
        assertThat(colorAt(image, 9.06, 50.18)).isEqualTo(0xFFF47230);
        // between two centres there are no showers in between
        int[] colours = image.getRGB(0, 0, 512, 512, null, 0, 512);
        assertThat(Arrays.stream(colours).filter(colour -> colour >>> 24 != 0).distinct().toArray()).containsExactly(0xFFF47230);
    }

    @Test
    void testOutsideOfTheAreaIsTransparent() throws IOException {
        BufferedImage image = draw(ThermalLayer.COVER, filled(ThermalValue.COVER, 100), filled(ThermalValue.CLIMB, 1), 100, 40);
        assertThat(image.getRGB(0, 0, 512, 512, null, 0, 512)).containsOnly(image.getRGB(0, 0));
        assertThat(image.getRGB(0, 0) >>> 24).isZero();
    }
}
