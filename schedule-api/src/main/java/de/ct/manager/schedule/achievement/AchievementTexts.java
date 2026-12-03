package de.ct.manager.schedule.achievement;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Names and descriptions of the achievements per language, from the table {@code achievement_text}. The texts only
 * change with a Flyway migration, i.e. with a deployment, so they are read once on first use and kept in memory for the
 * lifetime of the application (no invalidation needed).
 * <p>
 * The language comes from the {@code Accept-Language} header of the request (the UI sends its own language): the first
 * listed language that has texts wins, otherwise English ({@link #FALLBACK}). Read with plain JDBC on purpose: the
 * table holds data of the migration, a JPA entity would make the tests' Hibernate schema recreate it empty.
 */
@Slf4j
@Component
public class AchievementTexts {

    /** Language of every achievement and fallback of all others. */
    public static final String FALLBACK = "en";

    private final JdbcTemplate jdbcTemplate;
    private final AchievementCatalog catalog;
    /** language → key → text; null until first loaded. */
    private volatile Map<String, Map<String, AchievementText>> texts;
    private final Set<String> reportedMissing = ConcurrentHashMap.newKeySet();

    @Autowired
    public AchievementTexts(JdbcTemplate jdbcTemplate, AchievementCatalog catalog) {
        this.jdbcTemplate = jdbcTemplate;
        this.catalog = catalog;
    }

    /** Fixed texts, for tests: language → key → text. */
    public AchievementTexts(Map<String, Map<String, AchievementText>> texts, AchievementCatalog catalog) {
        this.jdbcTemplate = null;
        this.catalog = catalog;
        this.texts = copy(texts);
    }

    /** The languages with texts, e.g. {@code [de, en]}. */
    public Set<String> languages() {
        return texts().keySet();
    }

    /**
     * The language to answer a request in: the first language of the {@code Accept-Language} header that has texts,
     * else {@link #FALLBACK}. A missing or malformed header means the fallback.
     */
    public String language(String acceptLanguage) {
        if (acceptLanguage != null && !acceptLanguage.isBlank()) {
            try {
                for (Locale.LanguageRange range : Locale.LanguageRange.parse(acceptLanguage)) {
                    if (range.getWeight() <= 0) {
                        continue;
                    }
                    String language = range.getRange().split("-", 2)[0].toLowerCase(Locale.ROOT);
                    if (texts().containsKey(language)) {
                        return language;
                    }
                }
            } catch (IllegalArgumentException e) {
                log.debug("Ignoring malformed Accept-Language header {}", acceptLanguage);
            }
        }
        return FALLBACK;
    }

    /**
     * Name and description of the achievement in the language, else in English. An achievement without any text (a
     * migration is missing) shows its key, so the overview still works; it is logged once.
     */
    public AchievementText of(String key, String language) {
        Map<String, Map<String, AchievementText>> all = texts();
        AchievementText text = all.getOrDefault(language, Map.of()).get(key);
        if (text == null) {
            text = all.getOrDefault(FALLBACK, Map.of()).get(key);
        }
        if (text == null) {
            if (reportedMissing.add(key)) {
                log.error("Achievement {} has no text, not even in English: add it to the table achievement_text", key);
            }
            return new AchievementText(key, "");
        }
        return text;
    }

    /** Logs at start every achievement of the catalog without English text, so a forgotten migration shows up early. */
    @EventListener(ApplicationReadyEvent.class)
    public void checkCatalog() {
        List<String> missing = missingFallback();
        if (!missing.isEmpty()) {
            log.error("Achievements without English text in achievement_text: {}", missing);
        }
    }

    /** Keys of the catalog without an English text. */
    public List<String> missingFallback() {
        Map<String, AchievementText> english = texts().getOrDefault(FALLBACK, Map.of());
        return catalog.all().stream().map(AchievementDefinition::key).filter(key -> !english.containsKey(key)).toList();
    }

    private Map<String, Map<String, AchievementText>> texts() {
        Map<String, Map<String, AchievementText>> loaded = texts;
        if (loaded == null) {
            synchronized (this) {
                loaded = texts;
                if (loaded == null) {
                    loaded = load();
                    texts = loaded;
                }
            }
        }
        return loaded;
    }

    private Map<String, Map<String, AchievementText>> load() {
        Map<String, Map<String, AchievementText>> loaded = new HashMap<>();
        jdbcTemplate.query("SELECT achievement_key, language, name, description FROM achievement_text", row -> {
            loaded.computeIfAbsent(row.getString("language"), language -> new HashMap<>())
                    .put(row.getString("achievement_key"), new AchievementText(row.getString("name"), row.getString("description")));
        });
        log.info("Loaded achievement texts in {}", loaded.keySet());
        return copy(loaded);
    }

    private static Map<String, Map<String, AchievementText>> copy(Map<String, Map<String, AchievementText>> texts) {
        Map<String, Map<String, AchievementText>> copy = new HashMap<>();
        texts.forEach((language, byKey) -> copy.put(language, Map.copyOf(byKey)));
        return Map.copyOf(copy);
    }
}
