package de.ct.manager.schedule.winch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** A rope of the winch. */
@Entity
@Table(name = "winch_rope")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchRope extends WinchOption {

    /**
     * Correction of the total: the total of the rope is this plus the launches counted per day. Setting the total (e.g.
     * resetting it to 0) stores the difference, so it is negative after a reset.
     */
    @Column(name = "launch_offset", nullable = false)
    private int launchOffset;
}
