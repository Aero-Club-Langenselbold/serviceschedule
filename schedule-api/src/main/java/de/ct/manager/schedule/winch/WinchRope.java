package de.ct.manager.schedule.winch;

import java.time.LocalDate;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * A rope of the winch. A retired rope ("ausgebucht") stays with its entries, but is no longer in use: it is not listed
 * in the settings, cannot be chosen and its launches and incidents are closed (see {@link WinchRopeRetirement}).
 */
@Entity
@Table(name = "winch_rope", uniqueConstraints = @UniqueConstraint(name = "winch_rope_name_unique", columnNames = { "name", "retirement_key" }))
@AttributeOverride(name = "name", column = @Column(name = "name", length = 100, nullable = false))
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchRope extends WinchOption {

    /** '' while the rope is in use, its own id once retired: names are unique among the ropes in use only. */
    public static final String IN_USE = "";

    /**
     * Correction of the total: the total of the rope is this plus the launches counted per day. Setting the total (e.g.
     * resetting it to 0) stores the difference, so it is negative after a reset.
     */
    @Column(name = "launch_offset", nullable = false)
    private int launchOffset;

    @ColumnDefault("''")
    @Column(name = "retirement_key", length = 36, nullable = false)
    private String retirementKey = IN_USE;

    /** The day the rope was put into service, null for ropes created before this was recorded. */
    private LocalDate inServiceSince;

    public boolean isRetired() {
        return !IN_USE.equals(retirementKey);
    }
}
