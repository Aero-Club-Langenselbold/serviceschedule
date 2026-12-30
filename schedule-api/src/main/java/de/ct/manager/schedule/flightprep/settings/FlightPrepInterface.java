package de.ct.manager.schedule.flightprep.settings;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** What a club changed about an interface, and how reading it went; a new object is the default. */
@Entity
@Table(name = "flight_prep_interface", uniqueConstraints = @UniqueConstraint(name = "flight_prep_interface_kind_unique", columnNames = { "tenant_id", "kind" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class FlightPrepInterface extends AbstractTenantEntity {

    private static final long serialVersionUID = 1L;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 20, nullable = false, updatable = false)
    private InterfaceKind kind;

    /** {@code null}: the default of the kind. */
    @Column(name = "address", length = 500)
    private String address;

    /** Encrypted. Belongs to the address it was entered for and never goes to another one. */
    @Column(name = "api_key", length = 1000)
    @ToString.Exclude
    private String apiKey;

    @ColumnDefault("true")
    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    /** Of the last attempt, {@code null} if it succeeded. */
    @Enumerated(EnumType.STRING)
    @Column(name = "last_error", length = 20)
    private InterfaceError lastError;

    @Column(name = "last_error_at")
    private Instant lastErrorAt;

    /** The first failure since the last success. */
    @Column(name = "failing_since")
    private Instant failingSince;

    /** The administrators were told about it. */
    @ColumnDefault("false")
    @Column(name = "failure_reported", nullable = false)
    private boolean failureReported;

    /** When the stored data was loaded. */
    @Column(name = "data_loaded_at")
    private Instant dataLoadedAt;

    public FlightPrepInterface() {
    }

    FlightPrepInterface(InterfaceKind kind) {
        this.kind = kind;
    }

    public String effectiveAddress() {
        return address == null ? kind.defaultAddress() : address;
    }
}
