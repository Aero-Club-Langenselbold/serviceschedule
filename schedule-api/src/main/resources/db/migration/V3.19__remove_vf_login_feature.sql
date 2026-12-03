-- The Vereinsflieger sign in no longer depends on a feature flag: it is used whenever an API key is set (common setting
-- vf_api_key, encrypted, or vf.api.key of the configuration as fallback).
DELETE FROM feature_flags_roles WHERE feat_uid = 'vfLoginFeature';
DELETE FROM feature_flags_custom_properties WHERE feat_uid = 'vfLoginFeature';
DELETE FROM feature_flags_features WHERE feat_uid = 'vfLoginFeature';
