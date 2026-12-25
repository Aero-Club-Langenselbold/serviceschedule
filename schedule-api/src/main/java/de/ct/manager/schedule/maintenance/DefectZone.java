package de.ct.manager.schedule.maintenance;

/**
 * A part of an aircraft on its schema ({@link MaintenanceAircraftSchema}) where a defect is ({@link DefectLocation}). Which parts an
 * aircraft has follows from its schema ({@link MaintenanceAircraftSchema#zones()}); the UI draws and translates them
 * ({@code composables/useAircraftSchema.ts}, {@code maintenance.schema.zones.*}). Stored as text (check constraint): never rename one.
 */
public enum DefectZone {
    WING_LEFT, WING_RIGHT, AILERON_LEFT, AILERON_RIGHT, FLAP_LEFT, FLAP_RIGHT, AIRBRAKE_LEFT, AIRBRAKE_RIGHT, WINGLET_LEFT, WINGLET_RIGHT,
    STRUT_LEFT, STRUT_RIGHT,
    STABILIZER_LEFT, STABILIZER_RIGHT, ELEVATOR_LEFT, ELEVATOR_RIGHT, FIN, RUDDER,
    VTAIL_LEFT, VTAIL_RIGHT, RUDDERVATOR_LEFT, RUDDERVATOR_RIGHT,
    NOSE, COCKPIT, CANOPY, FUSELAGE, TAIL_BOOM, COWLING, PROPELLER, ENGINE_BAY,
    MAIN_WHEEL, NOSE_WHEEL, TAIL_WHEEL, MAIN_GEAR_LEFT, MAIN_GEAR_RIGHT
}
