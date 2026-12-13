package de.ct.manager.schedule.participant;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * A member status of the club (Vereinsflieger "Mitgliedsstatus", e.g. "Aktiv" or "Fördernd") and what it means for the
 * service plans; maintained by schedule administrators. Members are matched to it by name ignoring case and spaces.
 */
@Entity
@Table(name = "member_status",
        uniqueConstraints = @UniqueConstraint(name = "member_status_name_unique", columnNames = { "tenant_id", "name" }))
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class MemberStatus extends AbstractTenantEntity {

    public static final int NAME_LENGTH = 50;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;

    /** Members with this status get the services of the import (functions and services added at import). */
    @Column(name = "add_to_schedule", nullable = false)
    private boolean addToSchedule;

    /** Default answer of members with this status: "I can" ({@code true}) or "I cannot". */
    @Column(name = "default_available", nullable = false)
    private boolean defaultAvailable;

    @Column(nullable = false)
    private int position;

    public MemberStatus(String name, boolean addToSchedule, boolean defaultAvailable, int position) {
        this.name = name;
        this.addToSchedule = addToSchedule;
        this.defaultAvailable = defaultAvailable;
        this.position = position;
    }

    /** The key a status is compared by: trimmed, lower case, inner spaces collapsed; {@code ""} for none. */
    public static String key(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
