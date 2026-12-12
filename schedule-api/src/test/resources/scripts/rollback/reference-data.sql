-- Data as production has it at the reference point (V3.43), loaded before migrating up in MigrationRollbackPostgresTest.
-- Extend it with the tables a new migration touches.
INSERT INTO auth_user (id, version, username, password, display_name) VALUES
    ('u-admin', 0, 'admin@club.de', 'admin@club.de', 'Ada Admin'),
    ('u-member', 0, 'member@club.de', 'member@club.de', 'Max Member'),
    -- registered locally (BCrypt hash)
    ('u-local', 0, 'local@club.de', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi', 'Lea Local'),
    ('u-gone', 0, '0000@deleted.invalid', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi', 'Gone');
UPDATE auth_user SET deleted_at = TIMESTAMP '2026-01-01 10:00:00' WHERE id = 'u-gone';

INSERT INTO auth_user_roles (user_id, role_id) VALUES
    ('u-admin', '00000000-0000-0000-0000-000000000002'),
    ('u-admin', '00000000-0000-0000-0000-000000000001'),
    ('u-member', '00000000-0000-0000-0000-000000000001'),
    ('u-local', '00000000-0000-0000-0000-000000000001');

INSERT INTO auth_user_permissions (user_id, permission) VALUES ('u-member', 'PERMISSION_MAINTENANCE_MANAGE');
