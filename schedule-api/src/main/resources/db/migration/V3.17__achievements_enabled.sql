-- The first achievements exist (de.ct.manager.schedule.achievement.Achievements): switch the trophies on.
UPDATE feature_flags_features SET "enable" = 1 WHERE feat_uid = 'achievementsFeature';
