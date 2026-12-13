INSERT INTO auth_user(id, version, username, password) VALUES
    ('1234', 0, 'test@test.com', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi'),
    ('5678', 0, 'admin@test.de', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi');

-- members of the club; the membership has the id of the account, as the ones of V4.3
INSERT INTO tenant_membership (id, version, user_id) VALUES ('1234', 0, '1234'), ('5678', 0, '5678');

INSERT INTO tenant_membership_role (membership_id, role) VALUES ('1234', 'ROLE_USER'), ('5678', 'ROLE_ADMIN');
