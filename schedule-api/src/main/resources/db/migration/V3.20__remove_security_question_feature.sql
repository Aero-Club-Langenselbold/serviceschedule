-- The security question belongs to the Vereinsflieger sign in: it is asked whenever an API key is set (it keeps
-- guesses away from Vereinsflieger) and never for the local sign in, so it needs no feature flag any more.
DELETE FROM feature_flags_roles WHERE feat_uid = 'securityQuestionFeature';
DELETE FROM feature_flags_custom_properties WHERE feat_uid = 'securityQuestionFeature';
DELETE FROM feature_flags_features WHERE feat_uid = 'securityQuestionFeature';
