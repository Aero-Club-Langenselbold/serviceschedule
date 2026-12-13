-- Rollback of V4.2__request_author_account.sql: requests written since belong to the member of their author's e-mail
-- address again; the name is only kept for requests without member.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

UPDATE request SET participant_id = (
    SELECT MIN(p.id) FROM participant p JOIN auth_user u ON LOWER(u.username) = LOWER(p.email) WHERE u.id = request.author_user_id)
WHERE participant_id IS NULL AND author_user_id IS NOT NULL;
UPDATE request SET author_name = NULL WHERE participant_id IS NOT NULL;

ALTER TABLE request DROP COLUMN tenant_id;
ALTER TABLE request DROP COLUMN author_user_id;

DELETE FROM flyway_schema_history WHERE version = '4.2';
