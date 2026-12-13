-- The bug list is shared by all clubs, so a request belongs to the account that wrote it, no longer to a member of a
-- club: author_user_id replaces participant_id (kept until the tenancy work is finished, but no longer written), and
-- author_name is the name the author had when writing it. The club is only shown, hence no NOT NULL and no cascade.
-- Rollback: db/rollback/U4.2__request_author_account.sql.
ALTER TABLE request ADD COLUMN author_user_id character varying(36);
ALTER TABLE request ADD CONSTRAINT fk_request_author_user FOREIGN KEY (author_user_id) REFERENCES auth_user(id) ON DELETE SET NULL;
CREATE INDEX idx_request_author_user ON request (author_user_id);

ALTER TABLE request ADD COLUMN tenant_id character varying(36);
ALTER TABLE request ADD CONSTRAINT fk_request_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE SET NULL;
CREATE INDEX idx_request_tenant ON request (tenant_id);

UPDATE request SET tenant_id = '7e0a0000-0000-4000-8000-000000000001';
-- the account of the member, by e-mail address ignoring case as the application did (MIN: accounts may differ in case only)
UPDATE request SET author_user_id = (
    SELECT MIN(u.id) FROM auth_user u JOIN participant p ON LOWER(p.email) = LOWER(u.username)
    WHERE p.id = request.participant_id AND u.deleted_at IS NULL)
WHERE participant_id IS NOT NULL;
UPDATE request SET author_name = (SELECT p.lastname || ', ' || p.firstname FROM participant p WHERE p.id = request.participant_id)
WHERE participant_id IS NOT NULL;
