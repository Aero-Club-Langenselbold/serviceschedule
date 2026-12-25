package de.ct.manager.schedule.maintenance;

import java.util.EnumSet;
import java.util.Set;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The schema of an aircraft (only category {@code AIRCRAFT}), on which defects are marked ({@link DefectLocation}). It is not a picture
 * but a few properties the UI draws a uniform schematic drawing from ({@code components/maintenance/aircraft-schema.vue}), per aircraft
 * because aircraft of the same type differ (winglets, engine). The parts the drawing has are {@link #zones()}.
 */
@Entity
@Table(name = "maintenance_aircraft_schema",
        uniqueConstraints = @UniqueConstraint(name = "maintenance_aircraft_schema_aircraft_unique", columnNames = "aircraft_id"))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceAircraftSchema extends AbstractTenantEntity {

    /** The propulsion: none (glider), a retractable engine behind the cockpit, an electric sustainer in the nose or an engine in the nose. */
    public enum Engine { NONE, RETRACTABLE, FES, NOSE }

    public enum Tail { T, CROSS, CONVENTIONAL, V }

    public enum WingPosition { HIGH, MID, LOW }

    /** The span compared to the length of the fuselage: long (glider), medium (motor glider), short (tow plane). */
    public enum WingSpan { LONG, MEDIUM, SHORT }

    public enum Seats { SINGLE, TANDEM, SIDE_BY_SIDE }

    /** A main wheel in the fuselage (with tail wheel, and with nose wheel), a nose wheel with two main wheels, or two main wheels with tail wheel. */
    public enum LandingGear { CENTRAL, CENTRAL_NOSE, TRICYCLE, TAILDRAGGER }

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aircraft_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceAircraft aircraft;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Engine engine = Engine.NONE;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Tail tail = Tail.T;

    @Enumerated(EnumType.STRING)
    @Column(name = "wing_position", length = 20, nullable = false)
    private WingPosition wingPosition = WingPosition.MID;

    @Enumerated(EnumType.STRING)
    @Column(name = "wing_span", length = 20, nullable = false)
    private WingSpan wingSpan = WingSpan.LONG;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Seats seats = Seats.SINGLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "landing_gear", length = 20, nullable = false)
    private LandingGear landingGear = LandingGear.CENTRAL;

    @Column(nullable = false)
    private boolean winglets;

    @Column(nullable = false)
    private boolean flaps;

    @Column(nullable = false)
    private boolean airbrakes = true;

    @Column(name = "wing_struts", nullable = false)
    private boolean wingStruts;

    /** The parts of the drawing, mirrored by {@code schemaZones} in {@code composables/useAircraftSchema.ts}. */
    public Set<DefectZone> zones() {
        Set<DefectZone> zones = EnumSet.of(DefectZone.WING_LEFT, DefectZone.WING_RIGHT, DefectZone.AILERON_LEFT, DefectZone.AILERON_RIGHT,
                DefectZone.NOSE, DefectZone.COCKPIT, DefectZone.CANOPY, DefectZone.FUSELAGE, DefectZone.TAIL_BOOM);
        if (tail == Tail.V) {
            zones.addAll(EnumSet.of(DefectZone.VTAIL_LEFT, DefectZone.VTAIL_RIGHT, DefectZone.RUDDERVATOR_LEFT, DefectZone.RUDDERVATOR_RIGHT));
        } else {
            zones.addAll(EnumSet.of(DefectZone.FIN, DefectZone.RUDDER, DefectZone.STABILIZER_LEFT, DefectZone.STABILIZER_RIGHT,
                    DefectZone.ELEVATOR_LEFT, DefectZone.ELEVATOR_RIGHT));
        }
        if (flaps) {
            zones.addAll(EnumSet.of(DefectZone.FLAP_LEFT, DefectZone.FLAP_RIGHT));
        }
        if (airbrakes) {
            zones.addAll(EnumSet.of(DefectZone.AIRBRAKE_LEFT, DefectZone.AIRBRAKE_RIGHT));
        }
        if (winglets) {
            zones.addAll(EnumSet.of(DefectZone.WINGLET_LEFT, DefectZone.WINGLET_RIGHT));
        }
        if (wingStruts) {
            zones.addAll(EnumSet.of(DefectZone.STRUT_LEFT, DefectZone.STRUT_RIGHT));
        }
        switch (engine) {
            case NOSE -> zones.addAll(EnumSet.of(DefectZone.COWLING, DefectZone.PROPELLER));
            case FES -> zones.add(DefectZone.PROPELLER);
            case RETRACTABLE -> zones.add(DefectZone.ENGINE_BAY);
            case NONE -> { }
        }
        switch (landingGear) {
            case CENTRAL -> zones.addAll(EnumSet.of(DefectZone.MAIN_WHEEL, DefectZone.TAIL_WHEEL));
            case CENTRAL_NOSE -> zones.addAll(EnumSet.of(DefectZone.MAIN_WHEEL, DefectZone.NOSE_WHEEL, DefectZone.TAIL_WHEEL));
            case TRICYCLE -> zones.addAll(EnumSet.of(DefectZone.NOSE_WHEEL, DefectZone.MAIN_GEAR_LEFT, DefectZone.MAIN_GEAR_RIGHT));
            case TAILDRAGGER -> zones.addAll(EnumSet.of(DefectZone.MAIN_GEAR_LEFT, DefectZone.MAIN_GEAR_RIGHT, DefectZone.TAIL_WHEEL));
        }
        return zones;
    }
}
