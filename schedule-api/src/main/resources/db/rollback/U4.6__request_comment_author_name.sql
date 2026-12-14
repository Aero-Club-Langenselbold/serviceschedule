-- Rollback of V4.6__request_comment_author_name.sql: the old code looks up the name of the author itself.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

ALTER TABLE request_comment DROP COLUMN author_name;

DELETE FROM flyway_schema_history WHERE version = '4.6';
