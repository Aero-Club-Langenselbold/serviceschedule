package de.ct.manager.schedule.maintenance;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.util.PhotoUpload;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Image and small version of a {@link MaintenanceInventoryPhoto}; read with the queries of its repository, one at a time. */
@Entity
@Table(name = "maintenance_inventory_photo_content")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceInventoryPhotoContent extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "photo_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryPhoto photo;

    /** bytea in PostgreSQL; the length only matters for the schema Hibernate creates in the tests (H2). */
    @Column(nullable = false, length = PhotoUpload.MAX_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] data;

    @Column(length = PhotoUpload.MAX_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] thumbnail;
}
