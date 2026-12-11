INSERT INTO request (id, version, headline, description, type, status, created_at) VALUES
('1a2b3c4d-5678-90ab-cdef-1234567890ab', 0, 'Bug in Login', 'The login page throws a 500 error when incorrect credentials are entered.', 'BUG', 'OPEN', '2025-04-06 10:00:00'),
('2b3c4d5e-6789-01bc-defg-2345678901bc', 0, 'Feature Request: Dark Mode', 'Add a dark mode option to improve usability at night.', 'FEATURE', 'IN_PROGRESS', '2025-04-05 15:30:00'),
('3c4d5e6f-7890-12cd-efgh-3456789012cd', 0, 'UI Improvement: Button Alignment', 'The submit button is misaligned on the registration page.', 'FEATURE', 'CLOSED', '2025-04-04 09:45:00'),
('4d5e6f7g-8901-23de-fghi-4567890123de', 0, 'Bug in Report Generation', 'Reports are not generated for dates in the past.', 'BUG', 'OPEN', '2025-04-03 14:20:00'),
('5e6f7g8h-9012-34ef-ghij-5678901234ef', 0, 'Feature Request: Export to CSV', 'Allow exporting data to CSV format for offline analysis.', 'FEATURE', 'OPEN', '2025-04-02 11:10:00');

INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth) VALUES
    ('4711', 0, 'Donald', 'Duck', 'test@test.com', 'AVAILABLE', '1934-06-09');
-- the bug list is managed by super administrators: admin@test.de is one here (as every administrator after V3.44)
INSERT INTO auth_user_roles (user_id, role_id) VALUES ('5678', '00000000-0000-0000-0000-000000000006');
