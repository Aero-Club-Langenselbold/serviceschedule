package de.ct.manager.schedule.flightprep.planning;

import java.math.BigDecimal;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** What the course calculation needs of an aircraft of the club. Speeds in km/h, sink and climb in m/s, all optional. */
@Entity
@Table(name = "flight_prep_aircraft", uniqueConstraints = @UniqueConstraint(name = "flight_prep_aircraft_registration_unique", columnNames = { "tenant_id", "registration" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class FlightPrepAircraft extends AbstractTenantEntity {

    private static final long serialVersionUID = 1L;

    @Column(name = "aircraft_type", length = 100, nullable = false)
    private String type;

    @Column(name = "registration", length = 20, nullable = false)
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
}
