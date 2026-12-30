-- Performance and deviation table belong to the aircraft of the club: type and registration then come from there. Entries without
-- aircraft_id are further ones with a name of their own. ballast: JSON object with the litres of water and the values with them.
ALTER TABLE flight_prep_aircraft ADD COLUMN aircraft_id character varying(36);
ALTER TABLE flight_prep_aircraft ADD COLUMN ballast text;
ALTER TABLE flight_prep_aircraft ALTER COLUMN aircraft_type DROP NOT NULL;
ALTER TABLE flight_prep_aircraft ALTER COLUMN registration DROP NOT NULL;

-- what was taken over from the aircraft of the club by hand
UPDATE flight_prep_aircraft SET aircraft_id = (SELECT MIN(a.id) FROM maintenance_aircraft a
    WHERE a.tenant_id = flight_prep_aircraft.tenant_id AND a.category = 'AIRCRAFT' AND LOWER(a.registration) = LOWER(flight_prep_aircraft.registration));
UPDATE flight_prep_aircraft SET aircraft_type = NULL, registration = NULL WHERE aircraft_id IS NOT NULL;

ALTER TABLE flight_prep_aircraft ADD CONSTRAINT flight_prep_aircraft_aircraft_unique UNIQUE (aircraft_id);
ALTER TABLE flight_prep_aircraft ADD CONSTRAINT fk_flight_prep_aircraft_aircraft FOREIGN KEY (aircraft_id) REFERENCES maintenance_aircraft(id) ON DELETE CASCADE;
ALTER TABLE flight_prep_aircraft ADD CONSTRAINT flight_prep_aircraft_name_check CHECK (aircraft_id IS NOT NULL OR (aircraft_type IS NOT NULL AND registration IS NOT NULL));
