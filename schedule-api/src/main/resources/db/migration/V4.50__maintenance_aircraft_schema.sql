-- The schema of an aircraft, on which defects are marked: not a picture but a few properties the UI draws a uniform
-- schematic drawing of the aircraft from (top, bottom, left and right side). One per aircraft, only for the category
-- AIRCRAFT. Row level security: V4.51 (PostgreSQL).
CREATE TABLE maintenance_aircraft_schema (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    aircraft_id character varying(36) NOT NULL,
    engine character varying(20) NOT NULL,
    tail character varying(20) NOT NULL,
    wing_position character varying(20) NOT NULL,
    wing_span character varying(20) NOT NULL,
    seats character varying(20) NOT NULL,
    landing_gear character varying(20) NOT NULL,
    winglets boolean NOT NULL,
    flaps boolean NOT NULL,
    airbrakes boolean NOT NULL,
    wing_struts boolean NOT NULL,
    CONSTRAINT maintenance_aircraft_schema_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_aircraft_schema_aircraft_unique UNIQUE (aircraft_id),
    CONSTRAINT maintenance_aircraft_schema_engine CHECK (engine IN ('NONE', 'RETRACTABLE', 'FES', 'NOSE')),
    CONSTRAINT maintenance_aircraft_schema_tail CHECK (tail IN ('T', 'CROSS', 'CONVENTIONAL', 'V')),
    CONSTRAINT maintenance_aircraft_schema_wing_position CHECK (wing_position IN ('HIGH', 'MID', 'LOW')),
    CONSTRAINT maintenance_aircraft_schema_wing_span CHECK (wing_span IN ('LONG', 'MEDIUM', 'SHORT')),
    CONSTRAINT maintenance_aircraft_schema_seats CHECK (seats IN ('SINGLE', 'TANDEM', 'SIDE_BY_SIDE')),
    CONSTRAINT maintenance_aircraft_schema_landing_gear CHECK (landing_gear IN ('CENTRAL', 'CENTRAL_NOSE', 'TRICYCLE', 'TAILDRAGGER')),
    CONSTRAINT fk_maintenance_aircraft_schema_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_aircraft_schema_aircraft FOREIGN KEY (aircraft_id) REFERENCES maintenance_aircraft(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_aircraft_schema_tenant ON maintenance_aircraft_schema (tenant_id);

-- Where a defect is on the schema of its aircraft: view, part and the point within the part (0..1 each); all four or none.
-- The location stays when the schema changes or is deleted.
ALTER TABLE maintenance_defect ADD COLUMN location_view character varying(10);
ALTER TABLE maintenance_defect ADD COLUMN location_zone character varying(30);
ALTER TABLE maintenance_defect ADD COLUMN location_u double precision;
ALTER TABLE maintenance_defect ADD COLUMN location_v double precision;
ALTER TABLE maintenance_defect ADD CONSTRAINT maintenance_defect_location_complete CHECK (
    (location_view IS NULL AND location_zone IS NULL AND location_u IS NULL AND location_v IS NULL)
    OR (location_view IS NOT NULL AND location_zone IS NOT NULL AND location_u IS NOT NULL AND location_v IS NOT NULL));
ALTER TABLE maintenance_defect ADD CONSTRAINT maintenance_defect_location_view CHECK (location_view IN ('TOP', 'BOTTOM', 'LEFT', 'RIGHT'));
ALTER TABLE maintenance_defect ADD CONSTRAINT maintenance_defect_location_zone CHECK (location_zone IN (
    'WING_LEFT', 'WING_RIGHT', 'AILERON_LEFT', 'AILERON_RIGHT', 'FLAP_LEFT', 'FLAP_RIGHT', 'AIRBRAKE_LEFT', 'AIRBRAKE_RIGHT',
    'WINGLET_LEFT', 'WINGLET_RIGHT', 'STRUT_LEFT', 'STRUT_RIGHT',
    'STABILIZER_LEFT', 'STABILIZER_RIGHT', 'ELEVATOR_LEFT', 'ELEVATOR_RIGHT', 'FIN', 'RUDDER',
    'VTAIL_LEFT', 'VTAIL_RIGHT', 'RUDDERVATOR_LEFT', 'RUDDERVATOR_RIGHT',
    'NOSE', 'COCKPIT', 'CANOPY', 'FUSELAGE', 'TAIL_BOOM', 'COWLING', 'PROPELLER', 'ENGINE_BAY',
    'MAIN_WHEEL', 'NOSE_WHEEL', 'TAIL_WHEEL', 'MAIN_GEAR_LEFT', 'MAIN_GEAR_RIGHT'));
ALTER TABLE maintenance_defect ADD CONSTRAINT maintenance_defect_location_point CHECK (
    location_u BETWEEN 0 AND 1 AND location_v BETWEEN 0 AND 1);

-- the activity log of a defect records setting, changing and removing the location
ALTER TABLE maintenance_defect_event DROP CONSTRAINT maintenance_defect_event_action;
ALTER TABLE maintenance_defect_event ADD CONSTRAINT maintenance_defect_event_action
    CHECK (action IN ('REPORTED', 'UPDATED', 'COMMENTED', 'STARTED', 'DONE', 'REJECTED', 'REOPENED',
        'ASSIGNED', 'UNASSIGNED', 'SIGNED', 'UNSIGNED', 'LOGBOOK_LINKED', 'LOGBOOK_UNLINKED',
        'MATERIAL_ADDED', 'MATERIAL_CHANGED', 'MATERIAL_REMOVED', 'PHOTO_ADDED', 'PHOTO_REMOVED',
        'LOCATION_SET', 'LOCATION_CHANGED', 'LOCATION_REMOVED'));
