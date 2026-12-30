package de.ct.manager.schedule.flightprep.planning;

import java.math.BigDecimal;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * What the course calculation needs of an aircraft. Speeds in km/h, sink and climb in m/s, all optional. It belongs to an aircraft
 * of the club, which then has type and registration, or is a further one with its own.
 */
@Entity
@Table(name = "flight_prep_aircraft", uniqueConstraints = @UniqueConstraint(name = "flight_prep_aircraft_registration_unique", columnNames = { "tenant_id", "registration" }))
@Data
@EqualsAndHashCode(callSuper = true, exclude = "aircraft")
@ToString(exclude = "aircraft")
public class FlightPrepAircraft extends AbstractTenantEntity {

    private static final long serialVersionUID = 1L;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aircraft_id", unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private MaintenanceAircraft aircraft;

    @Column(name = "aircraft_type", length = 100)
    private String type;

    @Column(name = "registration", length = 20)
    private String registration;

    @Column(name = "glide_ratio", precision = 4, scale = 1)
    private BigDecimal glideRatio;

    @Column(name = "glide_speed")
    private Integer glideSpeed;

    @Column(name = "min_sink", precision = 4, scale = 2)
    private BigDecimal minSink;

    @Column(name = "min_sink_speed")
    private Integer minSinkSpeed;

    @Column(name = "climb", precision = 4, scale = 1)
    private BigDecimal climb;

    @Column(name = "climb_speed")
    private Integer climbSpeed;

    /** The true airspeed a leg starts with. */
    @Column(name = "cruise_speed")
    private Integer cruiseSpeed;

    /** JSON list of {@link RouteDtos.Deviation}. */
    @Column(name = "deviations", columnDefinition = "TEXT", nullable = false)
    private String deviations = "[]";

    /** JSON of {@link RouteDtos.Ballast}, {@code null} without water ballast. */
    @Column(name = "ballast", columnDefinition = "TEXT")
    private String ballast;
}
