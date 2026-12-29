-- The module FLIGHT_PREPARATION (docs/Modul Segelflug-Flugvorbereitung Datenquellen und Umsetzungsplan.md, phase 1) and the
-- right to administer it. No club uses it until a super administrator switches it on.
ALTER TABLE tenant_module DROP CONSTRAINT tenant_module_check;
ALTER TABLE tenant_module ADD CONSTRAINT tenant_module_check CHECK (module IN ('SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'CHECKLISTS', 'WINCH',
    'EVENTS', 'FLIGHT_PREPARATION', 'ALARM', 'ACHIEVEMENTS', 'STATISTICS'));

ALTER TABLE tenant_membership_permission DROP CONSTRAINT tenant_membership_permission_check;
ALTER TABLE tenant_membership_permission ADD CONSTRAINT tenant_membership_permission_check CHECK (permission IN (
    'PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE',
    'PERMISSION_MEMBER_MANAGE', 'PERMISSION_EVENT_MANAGE', 'PERMISSION_FLIGHT_PREPARATION_MANAGE'));

-- The interfaces of a club. Without a row, or with address null, the default of flightprep.settings.InterfaceKind applies.
-- api_key is encrypted (SecretCipher#encryptForTenant) and belongs to the address it was entered for.
-- data_loaded_at: when the stored data of the interface was loaded, so far only the aviation data of openAIP.
CREATE TABLE flight_prep_interface (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    kind character varying(20) NOT NULL,
    address character varying(500),
    api_key character varying(1000),
    enabled boolean DEFAULT true NOT NULL,
    last_success_at timestamp with time zone,
    last_error character varying(20),
    last_error_at timestamp with time zone,
    data_loaded_at timestamp with time zone,
    CONSTRAINT flight_prep_interface_pkey PRIMARY KEY (id),
    CONSTRAINT flight_prep_interface_kind_unique UNIQUE (tenant_id, kind),
    CONSTRAINT fk_flight_prep_interface_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT flight_prep_interface_kind_check CHECK (kind IN ('DWD', 'OPEN_METEO', 'AVIATION_WEATHER', 'OPENAIP', 'BASE_MAP', 'TERRAIN', 'AIP_LINK')),
    CONSTRAINT flight_prep_interface_error_check CHECK (last_error IN ('NOT_ALLOWED', 'REFUSED', 'RATE_LIMITED', 'UNREACHABLE', 'INVALID'))
);

-- The aviation data of openAIP, replaced as a whole by every import and read with plain JDBC (flightprep.aviation.AviationStore).
-- id is the one of openAIP, so a record keeps it over the imports. Geometries are GeoJSON, without PostGIS; the box
-- around them finds what a section of the map shows.
CREATE TABLE flight_prep_airspace (
    tenant_id character varying(36) NOT NULL,
    id character varying(36) NOT NULL,
    name character varying(200) NOT NULL,
    country character varying(2) NOT NULL,
    airspace_type character varying(30) NOT NULL,
    airspace_class character varying(12) NOT NULL,
    airspace_group character varying(20) NOT NULL,
    lower_value integer NOT NULL,
    lower_unit character varying(2) NOT NULL,
    lower_datum character varying(3) NOT NULL,
    upper_value integer NOT NULL,
    upper_unit character varying(2) NOT NULL,
    upper_datum character varying(3) NOT NULL,
    lower_metres integer NOT NULL,
    on_demand boolean NOT NULL,
    on_request boolean NOT NULL,
    by_notam boolean NOT NULL,
    frequency character varying(100),
    min_lon double precision NOT NULL,
    min_lat double precision NOT NULL,
    max_lon double precision NOT NULL,
    max_lat double precision NOT NULL,
    geometry text NOT NULL,
    CONSTRAINT flight_prep_airspace_pkey PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_flight_prep_airspace_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT flight_prep_airspace_group_check CHECK (airspace_group IN ('CONTROLLED', 'RESTRICTED', 'ZONE', 'GLIDING', 'CLASS_E', 'INFORMATION', 'OTHER')),
    CONSTRAINT flight_prep_airspace_unit_check CHECK (lower_unit IN ('M', 'FT', 'FL') AND upper_unit IN ('M', 'FT', 'FL')),
    CONSTRAINT flight_prep_airspace_datum_check CHECK (lower_datum IN ('GND', 'MSL', 'STD') AND upper_datum IN ('GND', 'MSL', 'STD'))
);
CREATE INDEX idx_flight_prep_airspace_position ON flight_prep_airspace (tenant_id, min_lon, max_lon);

CREATE TABLE flight_prep_airfield (
    tenant_id character varying(36) NOT NULL,
    id character varying(36) NOT NULL,
    name character varying(200) NOT NULL,
    icao character varying(10),
    country character varying(2) NOT NULL,
    airfield_type character varying(30) NOT NULL,
    lon double precision NOT NULL,
    lat double precision NOT NULL,
    elevation_metres integer,
    frequency character varying(100),
    runways text NOT NULL,
    ppr boolean NOT NULL,
    winch_only boolean NOT NULL,
    CONSTRAINT flight_prep_airfield_pkey PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_flight_prep_airfield_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_flight_prep_airfield_position ON flight_prep_airfield (tenant_id, lon);

CREATE TABLE flight_prep_reporting_point (
    tenant_id character varying(36) NOT NULL,
    id character varying(36) NOT NULL,
    name character varying(200) NOT NULL,
    country character varying(2) NOT NULL,
    lon double precision NOT NULL,
    lat double precision NOT NULL,
    compulsory boolean NOT NULL,
    airfields character varying(300),
    CONSTRAINT flight_prep_reporting_point_pkey PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_flight_prep_reporting_point_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_flight_prep_reporting_point_position ON flight_prep_reporting_point (tenant_id, lon);
