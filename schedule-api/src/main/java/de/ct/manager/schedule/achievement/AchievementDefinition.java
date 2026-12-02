package de.ct.manager.schedule.achievement;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One achievement of the catalog.
 *
 * @param key         stored in {@code user_achievement.achievement_key}; never rename it, users would lose the trophy
 * @param category    area the trophy is grouped under in the overview
 * @param icon        icon of the UI (Iconify name, e.g. {@code i-lucide-plane}), shown only once unlocked
 * @param name        title of the trophy
 * @param description what was done to unlock it; shown only once unlocked
 */
public record AchievementDefinition(String key, AchievementCategory category, String icon, LocalizedText name, LocalizedText description) {

    private static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]{0,59}");

    public AchievementDefinition {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Achievement key must be UPPER_SNAKE_CASE with at most 60 characters: " + key);
        }
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
    }
}
