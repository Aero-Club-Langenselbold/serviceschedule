-- Achievements ("Trophäen"): the catalog lives in the code (de.ct.manager.schedule.achievement.Achievements), this table
-- only records which user unlocked which achievement and when. Every user unlocks every achievement at most once.
-- achievement_key is the key of the catalog entry; keys are never renamed, rows of keys that left the catalog are
-- ignored. seen_at is set once the user was shown the toast, granted_by_id when an administrator granted it by hand.

CREATE TABLE user_achievement (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    user_id character varying(36) NOT NULL,
    achievement_key character varying(60) NOT NULL,
    unlocked_at timestamp with time zone NOT NULL,
    seen_at timestamp with time zone,
    granted_by_id character varying(36),
    CONSTRAINT user_achievement_pkey PRIMARY KEY (id),
    CONSTRAINT user_achievement_unique UNIQUE (user_id, achievement_key),
    CONSTRAINT fk_user_achievement_user FOREIGN KEY (user_id) REFERENCES auth_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_achievement_granted_by FOREIGN KEY (granted_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_user_achievement_key ON user_achievement (achievement_key);
CREATE INDEX idx_user_achievement_granted_by ON user_achievement (granted_by_id);

-- switched off until the first achievements exist; enable = 1 shows the trophies to everybody
INSERT INTO feature_flags_features (feat_uid, "enable", description, strategy, "expression", groupname)
VALUES ('achievementsFeature', 0, 'Achievements (trophies) for members', NULL, NULL, NULL);
