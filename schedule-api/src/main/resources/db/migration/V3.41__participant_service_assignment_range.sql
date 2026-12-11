-- Minimum and maximum number of services per plan move from the member to the member's service (one range per kind
-- of service). They replace the flag "auto_assign": 0/0 = only when the member asks for the service. A maximum of
-- NULL = no limit (formerly max_assignments = 0).
ALTER TABLE participant_service ADD COLUMN min_assignments int4 DEFAULT 0 NOT NULL;
ALTER TABLE participant_service ADD COLUMN max_assignments int4;

-- automatic assignment: the former limits of the member (0 or less as maximum = no limit)
UPDATE participant_service SET
    min_assignments = (SELECT LEAST(99, GREATEST(0, COALESCE(p.min_assignments, 0))) FROM participant p WHERE p.id = participant_service.participant_id),
    max_assignments = (SELECT CASE WHEN p.max_assignments IS NULL OR p.max_assignments <= 0 THEN NULL ELSE LEAST(99, p.max_assignments) END
                       FROM participant p WHERE p.id = participant_service.participant_id)
WHERE auto_assign IS NULL OR auto_assign = TRUE;

-- a maximum below the minimum was never reachable: the minimum is the maximum
UPDATE participant_service SET max_assignments = min_assignments WHERE max_assignments IS NOT NULL AND max_assignments < min_assignments;

-- no automatic assignment: only on request
UPDATE participant_service SET min_assignments = 0, max_assignments = 0 WHERE auto_assign = FALSE;

ALTER TABLE participant_service ADD CONSTRAINT ck_participant_service_assignments CHECK (
    min_assignments >= 0 AND min_assignments <= 99
    AND (max_assignments IS NULL OR (max_assignments >= min_assignments AND max_assignments <= 99)));

ALTER TABLE participant_service DROP COLUMN auto_assign;
ALTER TABLE participant DROP COLUMN min_assignments;
ALTER TABLE participant DROP COLUMN max_assignments;

ALTER TABLE participant_service_aud ADD COLUMN min_assignments int4;
ALTER TABLE participant_service_aud ADD COLUMN max_assignments int4;
ALTER TABLE participant_service_aud DROP COLUMN auto_assign;
ALTER TABLE participant_aud DROP COLUMN min_assignments;
ALTER TABLE participant_aud DROP COLUMN max_assignments;
