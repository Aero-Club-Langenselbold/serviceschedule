-- Range of services per plan a member gets for a newly given service (import, new member, service added), set by
-- schedule administrators in the settings; empty maximum = no limit. The former fixed values were 2 to 5.
INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('5f1d2c3a-7b0e-4c55-9a51-3b6c0e0d4a01', 0, 'default_min_assignments', '2');
INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('5f1d2c3a-7b0e-4c55-9a51-3b6c0e0d4a02', 0, 'default_max_assignments', '5');
