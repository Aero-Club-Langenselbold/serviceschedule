package de.ct.manager.schedule.achievement;

import java.util.Objects;

/**
 * Name and description of an achievement in one language. They are kept in the database ({@code achievement_text}),
 * not in the UI translations, so the condition of a locked achievement never reaches the browser.
 */
public record AchievementText(String name, String description) {

    public AchievementText {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
    }
}
