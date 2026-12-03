package de.ct.manager.schedule.maintenance;

import java.time.Instant;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.ColumnDefault;

/**
 * An aircraft, vehicle or other equipment (e.g. the winch) that is maintained in the workshop; its workshop periods are
 * {@link MaintenanceWorkshopSlot}s. The name stays "aircraft" for historical reasons, {@link #category} tells what it is.
 */
@Entity
@Table(name = "maintenance_aircraft")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceAircraft extends AbstractPersistentEntity {

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'AIRCRAFT'")
    @Column(length = 20, nullable = false)
    private EquipmentCategory category = EquipmentCategory.AIRCRAFT;

    @Column(name = "aircraft_type", length = 100, nullable = false)
    private String type;

    @Column(length = 20, nullable = false, unique = true)
    private String registration;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
