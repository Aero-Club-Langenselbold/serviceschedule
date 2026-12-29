-- Planning of routes (docs/Modul Segelflug-Flugvorbereitung Datenquellen und Umsetzungsplan.md, phase 2).

-- What the course calculation needs of an aircraft, kept by the administrators of the flight preparation. A list of its own, so
-- it needs none of the modules with equipment. deviations: JSON list of { heading, deviation }, the table in the cockpit.
CREATE TABLE flight_prep_aircraft (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    aircraft_type character varying(100) NOT NULL,
    registration character varying(20) NOT NULL,
    glide_ratio numeric(4, 1),
    glide_speed integer,
    min_sink numeric(4, 2),
    min_sink_speed integer,
    climb numeric(4, 1),
    climb_speed integer,
    cruise_speed integer,
    deviations text NOT NULL,
    CONSTRAINT flight_prep_aircraft_pkey PRIMARY KEY (id),
    CONSTRAINT flight_prep_aircraft_registration_unique UNIQUE (tenant_id, registration),
    CONSTRAINT fk_flight_prep_aircraft_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);

-- A route belongs to the member who planned it. shared: every member may read it. content: waypoints and the course
-- calculation as JSON (flightprep.planning.RouteDtos.RouteContent), always read and written as a whole.
CREATE TABLE flight_prep_route (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    user_id character varying(36) NOT NULL,
    name character varying(100) NOT NULL,
    shared boolean DEFAULT false NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    content text NOT NULL,
    CONSTRAINT flight_prep_route_pkey PRIMARY KEY (id),
    CONSTRAINT fk_flight_prep_route_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_flight_prep_route_user FOREIGN KEY (user_id) REFERENCES auth_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_flight_prep_route_tenant ON flight_prep_route (tenant_id, shared);
CREATE INDEX idx_flight_prep_route_user ON flight_prep_route (user_id);

INSERT INTO achievement_text (achievement_key, language, name, description) VALUES
    ('WIND_TRIANGLE_CALCULATED', 'de', 'Ambitionist', 'Berechne ein Winddreieck.'),
    ('WIND_TRIANGLE_CALCULATED', 'en', 'Overachiever', 'Calculate a wind triangle.');
