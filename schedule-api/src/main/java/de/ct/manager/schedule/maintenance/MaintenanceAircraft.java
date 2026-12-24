package de.ct.manager.schedule.maintenance;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.ColumnDefault;

/**
 * An aircraft, vehicle or other equipment (e.g. the winch) that is maintained in the workshop; its workshop periods are
 * {@link MaintenanceWorkshopSlot}s. The name stays "aircraft" for historical reasons, {@link #category} tells what it is.
 */
@Entity
@Table(name = "maintenance_aircraft",
        uniqueConstraints = @UniqueConstraint(name = "maintenance_aircraft_registration_unique", columnNames = { "tenant_id", "registration" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceAircraft extends AbstractTenantEntity {

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'AIRCRAFT'")
    @Column(length = 20, nullable = false)
    private EquipmentCategory category = EquipmentCategory.AIRCRAFT;

    @Column(name = "aircraft_type", length = 100, nullable = false)
    private String type;

    @Column(length = 20, nullable = false)
    private String registration;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** A link to the manual (flight manual, operating instructions); null while there is none or an uploaded one ({@link MaintenanceAircraftFile}). */
    @Column(name = "manual_url", length = 2000)
    private String manualUrl;
}
