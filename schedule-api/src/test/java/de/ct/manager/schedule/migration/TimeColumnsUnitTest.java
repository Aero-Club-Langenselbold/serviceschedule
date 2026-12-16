package de.ct.manager.schedule.migration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * The columns the migrations create (the other tests run on the schema Hibernate derives from the entities): points in
 * time are {@code timestamp with time zone}. Without zone are only local times, on purpose and listed here.
 */
class TimeColumnsUnitTest {

    @Test
    void testOnlyLocalTimesHaveNoTimeZone() throws Exception {
        String url = "jdbc:h2:mem:time-columns;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration").load().migrate();

        List<String> columns = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, "sa", ""); Statement statement = connection.createStatement()) {
            try (ResultSet rows = statement.executeQuery("SELECT LOWER(table_name || '.' || column_name) FROM information_schema.columns "
                    + "WHERE LOWER(table_schema) = 'public' AND data_type = 'TIMESTAMP' AND LOWER(table_name) <> 'flyway_schema_history' ORDER BY 1")) {
                while (rows.next()) {
                    columns.add(rows.getString(1));
                }
            }
            statement.execute("SHUTDOWN");
        }

        Assertions.assertThat(columns).containsExactlyInAnyOrder(
            // the times of a plan are the wall clock of the club
            "plan_entry.start_time", "plan_entry.end_time", "plan_entry_aud.start_time", "plan_entry_aud.end_time",
            // so are the ones of an event
            "club_event.starts_at", "club_event.ends_at",
            // UTC as received, and the time the device sends
            "alarm.alarm_timestamp", "alarm.system_timestamp");
    }
}
