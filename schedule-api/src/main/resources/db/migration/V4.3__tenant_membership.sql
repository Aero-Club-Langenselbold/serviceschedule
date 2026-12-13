-- Membership of an account in a club: roles, rights, kiosk PIN and name belong to it, auth_user only keeps the identity
-- (e-mail address, password, authenticator) and whether the account is a super administrator of the platform.
-- The former places (auth_user_roles, auth_user_permissions, auth_user.kiosk_pin, auth_user.display_name) stay until the
-- multi-club work is finished, but empty: nothing reads or updates them any more, and outdated rights, PINs and names
-- (also of people deleted later) must not be left behind. The rollback fills them again.
-- tenant_id has the default of V4.1__tenant_id.sql for the same reason as there.
-- Rollback: db/rollback/U4.3__tenant_membership.sql.
ALTER TABLE auth_user ADD COLUMN super_admin boolean DEFAULT false NOT NULL;

CREATE TABLE tenant_membership (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    tenant_id character varying(36) DEFAULT '7e0a0000-0000-4000-8000-000000000001' NOT NULL,
    user_id character varying(36) NOT NULL,
    -- BCrypt hash
    kiosk_pin character varying(128),
    -- last known name of the member, kept for the records of somebody who left
    display_name character varying(110),
    -- set when the membership ended; the row stays for the name
    deleted_at timestamp with time zone,
    CONSTRAINT tenant_membership_pkey PRIMARY KEY (id),
    CONSTRAINT tenant_membership_unique UNIQUE (tenant_id, user_id),
    CONSTRAINT fk_tenant_membership_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_tenant_membership_user FOREIGN KEY (user_id) REFERENCES auth_user(id) ON DELETE CASCADE
);
CREATE INDEX idx_tenant_membership_user ON tenant_membership (user_id);

CREATE TABLE tenant_membership_role (
    membership_id character varying(36) NOT NULL,
    role character varying(30) NOT NULL,
    tenant_id character varying(36) DEFAULT '7e0a0000-0000-4000-8000-000000000001' NOT NULL,
    CONSTRAINT tenant_membership_role_pkey PRIMARY KEY (membership_id, role),
    CONSTRAINT fk_tenant_membership_role_membership FOREIGN KEY (membership_id) REFERENCES tenant_membership(id) ON DELETE CASCADE,
    CONSTRAINT fk_tenant_membership_role_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT tenant_membership_role_check CHECK (role IN ('ROLE_USER', 'ROLE_ADMIN'))
);
CREATE INDEX idx_tenant_membership_role_tenant ON tenant_membership_role (tenant_id);

CREATE TABLE tenant_membership_permission (
    membership_id character varying(36) NOT NULL,
    permission character varying(50) NOT NULL,
    tenant_id character varying(36) DEFAULT '7e0a0000-0000-4000-8000-000000000001' NOT NULL,
    CONSTRAINT tenant_membership_permission_pkey PRIMARY KEY (membership_id, permission),
    CONSTRAINT fk_tenant_membership_permission_membership FOREIGN KEY (membership_id) REFERENCES tenant_membership(id) ON DELETE CASCADE,
    CONSTRAINT fk_tenant_membership_permission_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT tenant_membership_permission_check CHECK (permission IN (
        'PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE',
        'PERMISSION_MEMBER_MANAGE'))
);
CREATE INDEX idx_tenant_membership_permission_tenant ON tenant_membership_permission (tenant_id);

-- Every account is a member of the one club, deleted ones for their name. The id is the one of the account, which is
-- unique here; memberships created later have their own.
INSERT INTO tenant_membership (id, user_id, kiosk_pin, display_name, deleted_at)
SELECT id, id, kiosk_pin, display_name, deleted_at FROM auth_user;

INSERT INTO tenant_membership_role (membership_id, role)
SELECT ur.user_id, r.name FROM auth_user_roles ur JOIN auth_role r ON r.id = ur.role_id WHERE r.name IN ('ROLE_USER', 'ROLE_ADMIN');

INSERT INTO tenant_membership_permission (membership_id, permission)
SELECT user_id, permission FROM auth_user_permissions;

UPDATE auth_user SET super_admin = true WHERE id IN (
    SELECT ur.user_id FROM auth_user_roles ur JOIN auth_role r ON r.id = ur.role_id WHERE r.name = 'ROLE_SUPER_ADMIN');

DELETE FROM auth_user_roles;
DELETE FROM auth_user_permissions;
UPDATE auth_user SET kiosk_pin = NULL, display_name = NULL;
