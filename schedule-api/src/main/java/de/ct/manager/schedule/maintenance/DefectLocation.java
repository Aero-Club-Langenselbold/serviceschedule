package de.ct.manager.schedule.maintenance;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Where a defect is on the schema of its aircraft: a view, the part ({@link DefectZone}) and the point within that part, u and v from 0
 * to 1 in the frame of the part the UI draws (for wings and tail surfaces u from the root to the tip and v from the leading to the
 * trailing edge, for the fuselage u from the nose to the tail). Relative to the part and not to the picture, so the point stays on it
 * when the schema changes. A defect has one location at most (one defect per place).
 */
@Embeddable
public record DefectLocation(
        @NotNull @Enumerated(EnumType.STRING) @Column(name = "location_view", length = 10) DefectView view,
        @NotNull @Enumerated(EnumType.STRING) @Column(name = "location_zone", length = 30) DefectZone zone,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Column(name = "location_u") Double u,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Column(name = "location_v") Double v) {

    /** As the activity log keeps it, without language: zone and view, e.g. {@code WING_LEFT/BOTTOM}. */
    public String label() {
        return zone + "/" + view;
    }
}
