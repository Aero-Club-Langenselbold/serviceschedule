package de.ct.manager.schedule.achievement;

import java.util.Objects;

/**
 * A text in both languages of the UI. Names and descriptions of achievements live in the backend, not in the UI
 * translations, so the condition of a locked achievement never reaches the browser.
 */
public record LocalizedText(String de, String en) {

    public LocalizedText {
        Objects.requireNonNull(de, "German text missing");
        Objects.requireNonNull(en, "English text missing");
    }
}
