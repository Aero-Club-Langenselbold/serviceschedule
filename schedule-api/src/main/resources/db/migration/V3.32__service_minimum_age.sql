-- Minimum age per service: from this age a member may do the service alone (and accompany younger members on
-- services with at least two people). It replaces the fixed age of 18 of the plan generation, so existing services
-- keep 18 and nothing changes for them.

ALTER TABLE service ADD COLUMN minimum_age int4 DEFAULT 18 NOT NULL;
ALTER TABLE service ADD CONSTRAINT service_minimum_age CHECK (minimum_age BETWEEN 0 AND 99);
