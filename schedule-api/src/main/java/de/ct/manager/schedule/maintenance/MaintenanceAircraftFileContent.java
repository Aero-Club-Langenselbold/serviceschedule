package de.ct.manager.schedule.maintenance;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** The content of a {@link MaintenanceAircraftFile}. */
@Entity
@Table(name = "maintenance_aircraft_file_content")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceAircraftFileContent extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "file_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceAircraftFile file;

    /** bytea in PostgreSQL; the length only matters for the schema Hibernate creates in the tests (H2). */
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = AircraftFileService.MAX_MANUAL_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] data;
}
