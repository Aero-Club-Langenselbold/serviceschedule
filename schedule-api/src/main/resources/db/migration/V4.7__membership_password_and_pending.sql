-- password: opens only this club (BCrypt hash), set when somebody registers in a club with an account of another club
-- whose password they did not give. The account and its other clubs are not touched by it.
-- pending: the club added the member (import of the member list, users page), who has not signed in yet.
-- Rollback: db/rollback/U4.7__membership_password_and_pending.sql.
ALTER TABLE tenant_membership ADD COLUMN password character varying(128);
ALTER TABLE tenant_membership ADD COLUMN pending boolean DEFAULT false NOT NULL;
