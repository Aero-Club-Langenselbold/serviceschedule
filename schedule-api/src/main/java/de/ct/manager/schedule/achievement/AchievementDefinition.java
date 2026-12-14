package de.ct.manager.schedule.achievement;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import de.ct.manager.schedule.tenant.ClubModule;

/**
 * One achievement of the catalog.
 *
 * @param key         stored in {@code user_achievement.achievement_key}; never rename it, users would lose the trophy
 * @param category    area the trophy is grouped under in the overview
 * @param modules     the modules it is earned in, one is enough; empty for what every club has. Without any of them the
 *                    trophy does not exist for the club: hidden, not counted, but kept for those who hold it
 * @param icon        icon of the UI (Iconify name, e.g. {@code i-lucide-plane}), shown only once unlocked
 *
 * Name and description are kept per language in the table {@code achievement_text} ({@link AchievementTexts}).
 */
public record AchievementDefinition(String key, AchievementCategory category, Set<ClubModule> modules, String icon) {

    private static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]{0,59}");

    public AchievementDefinition {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Achievement key must be UPPER_SNAKE_CASE with at most 60 characters: " + key);
        }
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(icon, "icon");
        modules = Set.copyOf(modules);
    }

    /** An achievement of every club. */
    public AchievementDefinition(String key, AchievementCategory category, String icon) {
        this(key, category, Set.of(), icon);
    }

    public boolean isAvailable(Set<ClubModule> active) {
        return modules.isEmpty() || modules.stream().anyMatch(active::contains);
    }
}
