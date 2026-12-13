DELETE FROM tenant_membership;
DELETE FROM auth_user;

INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth, registration_key) VALUES
    ('4711', 0, 'Donald', 'Duck', 'test@test.com', 'AVAILABLE', '1934-06-09', '4711'),
    ('4712', 0, 'Mickey', 'Mouse', 'admin@test.de', 'AVAILABLE', '1928-11-18', '4711');