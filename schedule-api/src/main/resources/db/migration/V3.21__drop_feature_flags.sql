-- FF4j is gone: the last flag (achievementsFeature) was switched on for good, achievements are always active.
-- The Vereinsflieger sign in and its security question follow from the API key (V3.19, V3.20).
DROP TABLE IF EXISTS feature_flags_custom_properties;
DROP TABLE IF EXISTS feature_flags_roles;
DROP TABLE IF EXISTS feature_flags_features;
