package de.ct.manager.schedule.event;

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

/** The uploaded file of a {@link ClubEventMotion}, apart from it so that reading motions never loads files. */
@Entity
@Table(name = "club_event_motion_file")
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventMotionFile extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "motion_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEventMotion motion;

    /** bytea in PostgreSQL; the length only matters for the schema Hibernate creates in the tests (H2). */
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = MotionService.MAX_FILE_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] data;
}
