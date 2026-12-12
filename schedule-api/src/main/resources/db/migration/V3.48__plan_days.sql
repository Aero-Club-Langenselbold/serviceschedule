-- The bounds of a plan are calendar days. The user interface sent midnight in Germany, which the server (UTC) stored as
-- 22:00 or 23:00 of the day before, so the plans seemed to start and end a day early: these get the day that was chosen.
-- Values at midnight keep their day.
UPDATE plan SET date_from = CAST(date_from + INTERVAL '2' HOUR AS DATE), date_until = CAST(date_until + INTERVAL '2' HOUR AS DATE);
ALTER TABLE plan ALTER COLUMN date_from SET DATA TYPE date;
ALTER TABLE plan ALTER COLUMN date_until SET DATA TYPE date;

UPDATE plan_aud SET date_from = CAST(date_from + INTERVAL '2' HOUR AS DATE), date_until = CAST(date_until + INTERVAL '2' HOUR AS DATE);
ALTER TABLE plan_aud ALTER COLUMN date_from SET DATA TYPE date;
ALTER TABLE plan_aud ALTER COLUMN date_until SET DATA TYPE date;
