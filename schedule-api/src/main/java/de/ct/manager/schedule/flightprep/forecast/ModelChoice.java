package de.ct.manager.schedule.flightprep.forecast;

import java.util.List;

/** What the member chooses; {@code AUTO}: the finer model as far as it reaches, then the other one. */
public enum ModelChoice {
    AUTO(WeatherModel.ICON_D2, WeatherModel.ICON_EU),
    ICON_D2(WeatherModel.ICON_D2),
    ICON_EU(WeatherModel.ICON_EU);

    private final List<WeatherModel> models;

    ModelChoice(WeatherModel... models) {
        this.models = List.of(models);
    }

    /** The preferred one first. */
    List<WeatherModel> models() {
        return models;
    }
}
