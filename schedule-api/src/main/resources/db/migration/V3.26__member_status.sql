-- Participants become members: every member of the club is in the member list, only members with at least one
-- service are on the service plans.
--
-- member_status: the statuses of the club (Vereinsflieger "Mitgliedsstatus") and what they mean for the plans:
-- add_to_schedule = members with this status get the services of the import (functions and "add at import"),
-- default_available = their default answer is "I can" (else "I cannot") on dates they did not answer.
CREATE TABLE member_status (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    name character varying(50) NOT NULL,
    add_to_schedule boolean DEFAULT false NOT NULL,
    default_available boolean DEFAULT false NOT NULL,
    position int4 DEFAULT 0 NOT NULL,
    CONSTRAINT member_status_pkey PRIMARY KEY (id),
    CONSTRAINT member_status_name_unique UNIQUE (name)
);

-- the statuses the Vereinsflieger import took over until now (VFMemberImportService.IMPORTED_STATUSES) and "Fördernd"
INSERT INTO member_status (id, version, name, add_to_schedule, default_available, position) VALUES
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000001', 0, 'Aktiv', true, true, 0),
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000002', 0, 'Aktiv auf Probe', true, true, 1),
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000003', 0, 'Kombimitglied', true, true, 2),
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000004', 0, 'Passiv', true, false, 3),
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000005', 0, 'Passiv (fliegend)', true, false, 4),
    ('7d0c6a8e-1f0b-4d0e-9a51-000000000006', 0, 'Fördernd', false, false, 5);

-- the actual status of a member (free text, as Vereinsflieger spells it); unknown until the next import
ALTER TABLE participant ADD COLUMN member_status character varying(50);
ALTER TABLE participant_aud ADD COLUMN member_status character varying(50);

-- default answer of one member overriding the one of their status; NULL = the default of the status
ALTER TABLE participant ADD COLUMN availability_override character varying(15);
ALTER TABLE participant_aud ADD COLUMN availability_override character varying(15);
ALTER TABLE participant ADD CONSTRAINT participant_availability_override_check
    CHECK (availability_override IN ('AVAILABLE', 'UNAVAILABLE'));

-- the former status ACTIVE/INACTIVE was exactly this default: keep it for the members on the plans
UPDATE participant SET availability_override = CASE WHEN status = 'INACTIVE' THEN 'UNAVAILABLE' ELSE 'AVAILABLE' END
WHERE EXISTS (SELECT 1 FROM participant_service ps WHERE ps.participant_id = participant.id);

ALTER TABLE participant DROP COLUMN status;

-- new right "Mitglieder-Admin": the member list, adding and importing members
ALTER TABLE auth_user_permissions DROP CONSTRAINT auth_user_permissions_permission_check;
ALTER TABLE auth_user_permissions ADD CONSTRAINT auth_user_permissions_permission_check CHECK (permission IN (
    'PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE',
    'PERMISSION_MEMBER_MANAGE'));
