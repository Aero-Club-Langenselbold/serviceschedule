-- Points in time (Instant) are stored with time zone everywhere. The columns without one held the wall clock time of the
-- server, which is read here in the time zone of the session = the one of the JVM (UTC in production, see the Dockerfile).
ALTER TABLE auth_user ALTER COLUMN deleted_at SET DATA TYPE timestamp with time zone;
ALTER TABLE participant_winch_role ALTER COLUMN granted_at SET DATA TYPE timestamp with time zone;
ALTER TABLE participant_winch_role ALTER COLUMN totals_set_at SET DATA TYPE timestamp with time zone;
ALTER TABLE winch_training ALTER COLUMN created_at SET DATA TYPE timestamp with time zone;
ALTER TABLE winch_training ALTER COLUMN updated_at SET DATA TYPE timestamp with time zone;
ALTER TABLE winch_rope_retirement ALTER COLUMN retired_at SET DATA TYPE timestamp with time zone;
