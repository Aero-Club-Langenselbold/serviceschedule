package de.ct.manager.schedule.tenant;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.sql.DataSource;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.alarm.AlarmService;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.json.JsonMapper;

/**
 * All data of the current club as a ZIP: a JSON file per table, the photos, its logo and favicon. Every table with a
 * {@code tenant_id} is included without being named here, so new ones are never forgotten; what stays out is listed in
 * {@link #WITHHELD_TABLES} and {@link #WITHHELD_COLUMNS}. {@code TenantColumnsUnitTest} fails for a new column that
 * looks like a secret. Plain JDBC that names the club itself, on top of the row level security.
 */
@Slf4j
@Component
public class ClubExport {

    /**
     * One-time links, what single members have not read yet, the bug list, which belongs to the platform, and the ballots of
     * anonymous polls with who cast one: several exports during a poll would tell who chose what.
     */
    static final Set<String> WITHHELD_TABLES = Set.of("tenant_invitation", "user_notification", "request", "club_event_ballot", "club_event_poll_participation",
            // copies of openAIP, not data of the club
            "flight_prep_airspace", "flight_prep_airfield", "flight_prep_reporting_point",
            // most of them are private, not even administrators see them
            "flight_prep_route");

    /** Whatever opens something. The raw messages of the alarm system would undo the masking of its keys. */
    static final Set<String> WITHHELD_COLUMNS = Set.of("tenant_membership.password", "tenant_membership.kiosk_pin", "participant.registration_key",
            "participant_aud.registration_key", "alarm.raw_data", "club_event.join_code", "flight_prep_interface.api_key",
            // an account of the platform, the name is enough
            "platform_audit_log.actor_user_id");

    /**
     * Files in the database: content table → table that describes them (with {@code content_type}, {@code null} for a row without
     * file), the column of the content table that refers to it and where the files go.
     */
    private record FileTable(String contentTable, String describedBy, String reference, String folder) {
    }

    private static final List<FileTable> FILE_TABLES = List.of(new FileTable("winch_photo_content", "winch_photo", "photo_id", "files/winch/"),
            new FileTable("maintenance_logbook_photo_content", "maintenance_logbook_photo", "photo_id", "files/logbook/"),
            new FileTable("club_event_motion_file", "club_event_motion", "motion_id", "files/events/"),
            new FileTable("maintenance_aircraft_file_content", "maintenance_aircraft_file", "file_id", "files/aircraft/"),
            new FileTable("maintenance_defect_photo_content", "maintenance_defect_photo", "photo_id", "files/defects/"),
            new FileTable("maintenance_inventory_photo_content", "maintenance_inventory_photo", "photo_id", "files/inventory/"),
            new FileTable("operations_document_content", "operations_document", "document_id", "files/operations/"));

    /** Columns with files: they never get into the JSON. */
    static final Set<String> FILE_COLUMNS = Set.of("winch_photo_content.data", "maintenance_logbook_photo_content.data", "club_event_motion_file.data",
            "maintenance_aircraft_file_content.data", "maintenance_defect_photo_content.data", "operations_document_content.data",
            // the small version of an inventory photo is made from the photo, only the photo is exported
            "maintenance_inventory_photo_content.data", "maintenance_inventory_photo_content.thumbnail",
            "tenant_branding.logo", "tenant_branding.favicon");

    private static final Map<String, String> EXTENSIONS = Map.ofEntries(Map.entry("image/jpeg", ".jpg"), Map.entry("image/png", ".png"), Map.entry("image/webp", ".webp"),
            Map.entry("image/gif", ".gif"), Map.entry("image/svg+xml", ".svg"), Map.entry("image/x-icon", ".ico"), Map.entry("image/vnd.microsoft.icon", ".ico"),
            Map.entry("application/pdf", ".pdf"), Map.entry("text/plain", ".txt"), Map.entry("application/msword", ".doc"),
            Map.entry("application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx"), Map.entry("application/vnd.oasis.opendocument.text", ".odt"));

    private static final int FETCH_SIZE = 500;

    private record Column(String name, String type) {

        boolean isBinary() {
            return type.startsWith("bytea") || type.startsWith("binary");
        }
    }

    private final DataSource dataSource;
    private final CurrentTenant currentTenant;
    private final Tenants tenants;
    private final JsonMapper mapper = JsonMapper.builder().build();
    /** Clubs whose export is being written. */
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    public ClubExport(DataSource dataSource, CurrentTenant currentTenant, Tenants tenants) {
        this.dataSource = dataSource;
        this.currentTenant = currentTenant;
        this.tenants = tenants;
    }

    /**
     * Writes the export into a temporary file, which the caller deletes: so a failure is an error instead of half a
     * file, and a slow download keeps no connection. {@code 409} while another one of the club is being written.
     */
    public Path write() {
        String tenantId = currentTenant.id();
        Tenant tenant = tenants.find(tenantId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
        if (!running.add(tenantId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The data of the club is already being exported");
        }
        Path file = null;
        try {
            // only readable for the application
            file = Files.createTempFile("club-export-", ".zip");
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file)); Connection connection = dataSource.getConnection()) {
                export(connection, tenant, zip);
            }
            log.info("The data of the club {} was exported ({} bytes)", tenantId, Files.size(file));
            return file;
        } catch (IOException | SQLException | RuntimeException e) {
            delete(file);
            throw new IllegalStateException("The export of the club " + tenantId + " failed", e);
        } finally {
            running.remove(tenantId);
        }
    }

    public void delete(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.error("The export {} could not be deleted", file, e);
        }
    }

    /** In one transaction, so everything is of the same moment. The pool resets the connection afterwards. */
    private void export(Connection connection, Tenant tenant, ZipOutputStream zip) throws SQLException, IOException {
        connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        connection.setReadOnly(true);
        connection.setAutoCommit(false);
        try {
            zip.putNextEntry(new ZipEntry("README.txt"));
            try (InputStream readme = ClubExport.class.getResourceAsStream("/export/README.txt")) {
                readme.transferTo(zip);
            }
            zip.closeEntry();

            Map<String, Long> rows = new TreeMap<>();
            for (Map.Entry<String, List<Column>> table : tables(connection).entrySet()) {
                rows.put(name(table.getKey()), writeTable(connection, tenant.id(), table.getKey(), table.getValue(), zip));
            }
            writeFiles(connection, tenant.id(), zip);
            writeInfo(tenant, rows, zip);
        } finally {
            connection.rollback();
            connection.setAutoCommit(true);
        }
    }

    /** The tables of the club with the columns to export, spelled as the database does. */
    private static Map<String, List<Column>> tables(Connection connection) throws SQLException {
        Map<String, List<Column>> tables = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT c.table_name, c.column_name, c.data_type FROM information_schema.columns c "
                + "WHERE LOWER(c.table_schema) = 'public' AND EXISTS (SELECT 1 FROM information_schema.columns t WHERE t.table_schema = c.table_schema "
                + "AND t.table_name = c.table_name AND LOWER(t.column_name) = 'tenant_id') ORDER BY c.table_name, c.ordinal_position"); ResultSet row = statement.executeQuery()) {
            while (row.next()) {
                String table = row.getString(1);
                Column column = new Column(row.getString(2), name(row.getString(3)));
                boolean content = FILE_TABLES.stream().anyMatch(files -> files.contentTable().equals(name(table)));
                if (content || WITHHELD_TABLES.contains(name(table)) || WITHHELD_COLUMNS.contains(name(table) + "." + name(column.name()))
                        || "tenant_id".equals(name(column.name())) || column.isBinary()) {
                    continue;
                }
                tables.computeIfAbsent(table, key -> new ArrayList<>()).add(column);
            }
        }
        return tables;
    }

    private static String name(String spelled) {
        return spelled.toLowerCase(Locale.ROOT);
    }

    private static String quoted(String name) {
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }

    /** Answers the number of rows. Names come from the catalog of the database, never from a request. */
    private long writeTable(Connection connection, String tenantId, String table, List<Column> columns, ZipOutputStream zip) throws SQLException, IOException {
        String tableName = name(table);
        StringBuilder sql = new StringBuilder("SELECT ").append(columns.stream().map(column -> "t." + quoted(column.name())).collect(Collectors.joining(", ")));
        if (tableName.equals("tenant_membership")) {
            // the account itself is not part of the club: only the address, and only as long as it belongs here
            sql.append(", CASE WHEN t.deleted_at IS NULL THEN (SELECT u.username FROM auth_user u WHERE u.id = t.user_id) END");
        } else if (tableName.endsWith("_aud")) {
            sql.append(", (SELECT r.revtstmp FROM revinfo r WHERE r.rev = t.rev)");
        }
        sql.append(" FROM ").append(quoted(table)).append(" t WHERE t.tenant_id = ?");
        if (tableName.equals("common_settings")) {
            // only the known harmless ones: a new setting may be a secret
            sql.append(" AND t.setting_key IN (").append(SettingConstants.SCHEDULE_KEYS.stream().map(key -> "'" + key + "'").collect(Collectors.joining(", "))).append(")");
        }
        if (tableName.equals("club_event_public_vote")) {
            // nobody sees how a poll is going
            sql.append(" AND EXISTS (SELECT 1 FROM club_event_poll p WHERE p.id = t.poll_id AND p.result_at IS NOT NULL)");
        }
        sql.append(" ORDER BY 1").append(columns.size() > 1 ? ", 2" : "");

        long rows = 0;
        zip.putNextEntry(new ZipEntry("data/" + tableName + ".json"));
        try (PreparedStatement statement = connection.prepareStatement(sql.toString()); JsonGenerator json = json(zip)) {
            statement.setFetchSize(FETCH_SIZE);
            statement.setString(1, tenantId);
            json.writeStartArray();
            try (ResultSet row = statement.executeQuery()) {
                while (row.next()) {
                    writeRow(json, tableName, columns, row);
                    rows++;
                }
            }
            json.writeEndArray();
        }
        zip.closeEntry();
        return rows;
    }

    private static void writeRow(JsonGenerator json, String table, List<Column> columns, ResultSet row) throws SQLException {
        json.writeStartObject();
        String id = null;
        String contentType = null;
        for (int i = 0; i < columns.size(); i++) {
            String column = name(columns.get(i).name());
            Object value = value(row, i + 1, columns.get(i).type());
            if (table.equals("alarm") && column.equals("rfid_id")) {
                value = AlarmService.anonymizeRfid((String) value);
            }
            id = column.equals("id") ? (String) value : id;
            contentType = column.equals("content_type") ? (String) value : contentType;
            json.writePOJOProperty(column, value);
            if (table.equals("tenant_branding") && column.endsWith("_content_type") && value != null) {
                String picture = column.substring(0, column.indexOf('_'));
                json.writeStringProperty(picture + "_file", pictureFile(picture, (String) value));
            }
        }
        if (table.equals("tenant_membership")) {
            json.writeStringProperty("username", row.getString(columns.size() + 1));
        } else if (table.endsWith("_aud")) {
            long changedAt = row.getLong(columns.size() + 1);
            json.writeStringProperty("changed_at", row.wasNull() ? null : Instant.ofEpochMilli(changedAt).toString());
        }
        for (FileTable files : FILE_TABLES) {
            if (files.describedBy().equals(table) && contentType != null) {
                json.writeStringProperty("file", files.folder() + id + extension(contentType));
            }
        }
        json.writeEndObject();
    }

    /** PostgreSQL and H2 name the types of the columns nearly the same; the driver alone would lose the time zone. */
    private static Object value(ResultSet row, int index, String type) throws SQLException {
        if (type.startsWith("timestamp") && type.endsWith("with time zone")) {
            OffsetDateTime time = row.getObject(index, OffsetDateTime.class);
            return time == null ? null : time.toInstant().toString();
        }
        if (type.startsWith("timestamp")) {
            return text(row.getObject(index, LocalDateTime.class));
        }
        if (type.startsWith("time")) {
            return text(row.getObject(index, LocalTime.class));
        }
        return switch (type) {
            case "date" -> text(row.getObject(index, LocalDate.class));
            case "boolean", "smallint", "integer", "bigint", "numeric" -> row.getObject(index);
            default -> row.getString(index);
        };
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    /** One after another, a photo has up to 10 MB, a manual up to 50 MB. They are compressed already. */
    private void writeFiles(Connection connection, String tenantId, ZipOutputStream zip) throws SQLException, IOException {
        zip.setLevel(0);
        for (FileTable files : FILE_TABLES) {
            try (PreparedStatement statement = connection.prepareStatement("SELECT p.id, p.content_type, c.data FROM " + files.contentTable() + " c JOIN " + files.describedBy()
                    + " p ON p.id = c." + files.reference() + " AND p.tenant_id = c.tenant_id WHERE c.tenant_id = ? ORDER BY p.id")) {
                statement.setFetchSize(1);
                statement.setString(1, tenantId);
                try (ResultSet row = statement.executeQuery()) {
                    while (row.next()) {
                        writeFile(zip, files.folder() + row.getString(1) + extension(row.getString(2)), row.getBytes(3));
                    }
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("SELECT logo, logo_content_type, favicon, favicon_content_type FROM tenant_branding WHERE tenant_id = ?")) {
            statement.setString(1, tenantId);
            try (ResultSet row = statement.executeQuery()) {
                if (row.next()) {
                    writeFile(zip, pictureFile("logo", row.getString(2)), row.getBytes(1));
                    writeFile(zip, pictureFile("favicon", row.getString(4)), row.getBytes(3));
                }
            }
        }
        zip.setLevel(-1);
    }

    private static void writeFile(ZipOutputStream zip, String name, byte[] content) throws IOException {
        if (content != null) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        }
    }

    private static String pictureFile(String picture, String contentType) {
        return "files/" + picture + extension(contentType);
    }

    private static String extension(String contentType) {
        return contentType == null ? "" : EXTENSIONS.getOrDefault(contentType, "");
    }

    private void writeInfo(Tenant tenant, Map<String, Long> rows, ZipOutputStream zip) throws IOException {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", tenant.name());
        info.put("shortName", tenant.shortName());
        info.put("slug", tenant.slug());
        info.put("exportedAt", Instant.now().toString());
        info.put("formatVersion", 1);
        info.put("rows", rows);
        zip.putNextEntry(new ZipEntry("info.json"));
        try (JsonGenerator json = json(zip)) {
            json.writePOJO(info);
        }
        zip.closeEntry();
    }

    /** Closing it only ends the JSON, not the ZIP. */
    private JsonGenerator json(OutputStream zip) {
        return mapper.writerWithDefaultPrettyPrinter().createGenerator(new FilterOutputStream(zip) {

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                out.write(bytes, offset, length);
            }

            @Override
            public void close() throws IOException {
                flush();
            }
        });
    }
}
