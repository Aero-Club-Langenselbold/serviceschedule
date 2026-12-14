package de.ct.manager.schedule.platform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

/** The settings a new club starts with, see {@code db/template/new-club.sql}. */
@Component
public class ClubTemplate {

    private static final String SCRIPT = "db/template/new-club.sql";
    private static final Pattern ID = Pattern.compile(Pattern.quote("${uuid}"));

    private final JdbcTemplate jdbcTemplate;

    public ClubTemplate(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** For the current club, in the running transaction. */
    public void apply() {
        String script;
        try {
            script = new ClassPathResource(SCRIPT).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String statements = ID.matcher(script).replaceAll(match -> UUID.randomUUID().toString());
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new ByteArrayResource(statements.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
            return null;
        });
    }
}
