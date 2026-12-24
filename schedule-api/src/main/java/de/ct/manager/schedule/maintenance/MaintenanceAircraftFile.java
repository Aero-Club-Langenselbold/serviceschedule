package de.ct.manager.schedule.maintenance;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The photo or the uploaded manual of a {@link MaintenanceAircraft}; the content is in {@link MaintenanceAircraftFileContent}. A new
 * upload replaces the row, so its id changes with the file (the UI uses it to load a replaced photo anew).
 */
@Entity
@Table(name = "maintenance_aircraft_file",
        uniqueConstraints = @UniqueConstraint(name = "maintenance_aircraft_file_unique", columnNames = { "aircraft_id", "kind" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceAircraftFile extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aircraft_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceAircraft aircraft;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private AircraftFileKind kind;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "content_type", length = 100, nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt = Instant.now();
}
