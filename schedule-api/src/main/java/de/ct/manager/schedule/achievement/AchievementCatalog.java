package de.ct.manager.schedule.achievement;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** The known achievements ({@link Achievements#ALL}), looked up by key; tests provide a catalog of their own. */
@Component
public class AchievementCatalog {

    private final List<AchievementDefinition> definitions;
    private final Map<String, AchievementDefinition> byKey;

    @Autowired
    public AchievementCatalog() {
        this(Achievements.ALL);
    }

    public AchievementCatalog(List<AchievementDefinition> definitions) {
        Map<String, AchievementDefinition> keys = new LinkedHashMap<>();
        for (AchievementDefinition definition : definitions) {
            if (keys.putIfAbsent(definition.key(), definition) != null) {
                throw new IllegalArgumentException("Duplicate achievement key " + definition.key());
            }
        }
        this.definitions = List.copyOf(definitions);
        this.byKey = Map.copyOf(keys);
    }

    /** All achievements in the order of the overview. */
    public List<AchievementDefinition> all() {
        return definitions;
    }

    public Optional<AchievementDefinition> find(String key) {
        return Optional.ofNullable(key == null ? null : byKey.get(key));
    }

    public boolean contains(String key) {
        return key != null && byKey.containsKey(key);
    }

    /** Position of the achievement in the overview, -1 if unknown. */
    public int position(String key) {
        AchievementDefinition definition = byKey.get(key);
        return definition == null ? -1 : definitions.indexOf(definition);
    }
}
