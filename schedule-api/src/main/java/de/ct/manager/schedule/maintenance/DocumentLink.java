package de.ct.manager.schedule.maintenance;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Link to a document of a template or task, e.g. a maintenance manual. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DocumentLink {

    /** Name shown instead of the address, optional. */
    @Column(length = 100)
    private String title;

    /** Always http(s), see {@link MaintenanceInventoryService#website}. */
    @Column(length = 2048, nullable = false)
    private String url;
}
