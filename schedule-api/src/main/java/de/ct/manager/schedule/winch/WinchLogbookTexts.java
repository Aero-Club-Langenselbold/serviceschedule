package de.ct.manager.schedule.winch;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.tenant.CurrentTenant;
import lombok.extern.slf4j.Slf4j;

/**
 * The templates of the texts the winch book writes into the logbook ({@link WinchLogbookText}), table
 * {@code winch_logbook_text}: seeded by the migration, replaced by winch book administrators. Kept in memory until they
 * are saved, for each club its own. Plain JDBC on purpose (so every statement names the club): a JPA entity would make the tests' Hibernate schema recreate the table empty, so
 * the tests see the texts of the migration.
 */
@Slf4j
@Component
public class WinchLogbookTexts {

    private final JdbcTemplate jdbcTemplate;
    private final CurrentTenant currentTenant;
    /** By club; none until first loaded and after saving. */
    private final Map<String, Map<WinchLogbookText, String>> templates = new ConcurrentHashMap<>();

    public WinchLogbookTexts(JdbcTemplate jdbcTemplate, CurrentTenant currentTenant) {
        this.jdbcTemplate = jdbcTemplate;
        this.currentTenant = currentTenant;
    }

    /** Every template as written by the administrators; a missing row (never expected) is an empty text. */
    public Map<WinchLogbookText, String> templates() {
        String tenantId = currentTenant.id();
        Map<WinchLogbookText, String> current = templates.get(tenantId);
        if (current == null) {
            Map<WinchLogbookText, String> loaded = new EnumMap<>(WinchLogbookText.class);
            jdbcTemplate.query("SELECT text_key, template FROM winch_logbook_text WHERE tenant_id = ?", row -> {
                try {
                    loaded.put(WinchLogbookText.valueOf(row.getString("text_key")), row.getString("template"));
                } catch (IllegalArgumentException e) {
                    log.warn("Ignoring unknown winch logbook text {}", row.getString("text_key"));
                }
            }, tenantId);
            for (WinchLogbookText key : WinchLogbookText.values()) {
                if (!loaded.containsKey(key)) {
                    log.error("The winch logbook text {} is missing, the logbook leaves it out", key);
                }
            }
            current = Map.copyOf(loaded);
            templates.put(tenantId, current);
        }
        return current;
    }

    /** The parsed templates; a stored template that does not parse (never expected) is left out like a missing one. */
    public Map<WinchLogbookText, LogbookTemplate> parsed() {
        Map<WinchLogbookText, LogbookTemplate> parsed = new EnumMap<>(WinchLogbookText.class);
        templates().forEach((key, template) -> {
            try {
                parsed.put(key, key.parse(template));
            } catch (IllegalArgumentException e) {
                log.error("The winch logbook text {} is not valid ({}), the logbook leaves it out", key, e.getMessage());
            }
        });
        return parsed;
    }

    /**
     * Replaces all templates at once: every key once, each valid ({@code 400} with key and reason otherwise). Answers
     * whether anything changed.
     */
    public boolean save(Map<WinchLogbookText, String> requested) {
        for (WinchLogbookText key : WinchLogbookText.values()) {
            String template = requested.get(key);
            if (template == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing logbook text " + key);
            }
            try {
                key.parse(template);
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Logbook text " + key + ": " + e.getMessage());
            }
        }
        if (requested.equals(templates())) {
            return false;
        }
        String tenantId = currentTenant.id();
        for (WinchLogbookText key : WinchLogbookText.values()) {
            String template = requested.get(key);
            if (jdbcTemplate.update("UPDATE winch_logbook_text SET template = ? WHERE tenant_id = ? AND text_key = ?", template, tenantId, key.name()) == 0) {
                jdbcTemplate.update("INSERT INTO winch_logbook_text (tenant_id, text_key, template) VALUES (?, ?, ?)", tenantId, key.name(), template);
            }
        }
        templates.remove(tenantId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            // a read before the commit would cache the former texts again
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    templates.remove(tenantId);
                }
            });
        }
        return true;
    }
}
