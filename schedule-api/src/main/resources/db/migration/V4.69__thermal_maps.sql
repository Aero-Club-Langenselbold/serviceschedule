-- Thermal maps of the flight preparation: the maps themselves are files (flightprep.forecast.RasterStore), only their
-- trophy needs texts.
INSERT INTO achievement_text (achievement_key, language, name, description) VALUES
    ('THERMAL_FORECAST_VIEWED', 'de', 'Better safe than Außenlandung', 'Sieh dir eine Thermikprognose an.'),
    ('THERMAL_FORECAST_VIEWED', 'en', 'Better Safe than Outlanding', 'Look at a thermal forecast.');
