package de.ct.manager.schedule.maintenance;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The photo of a {@link MaintenanceInventoryItem}; image and small version are a {@link MaintenanceInventoryPhotoContent}, so
 * listing the items does not load them. A new upload replaces the row, so its id changes with the image (the UI uses it to
 * load a replaced photo anew).
 */
@Entity
@Table(name = "maintenance_inventory_photo")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceInventoryPhoto extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryItem item;

    @Column(length = 255)
    private String filename;

    @Column(length = 50, nullable = false)
    private String contentType;

    /** null: no small version was sent, the image itself is shown instead. */
    @Column(length = 50)
    private String thumbnailContentType;

    @Column(name = "size_bytes", nullable = false)
    private long size;

    @Column(nullable = false)
    private Instant uploadedAt = Instant.now();
}
