-- The bug list is shared by all clubs, but names belong to the members of a club: a comment keeps the name its author had
-- when writing it (like request.author_name), so it is also readable in another club. Null = shown as unknown.
-- Rollback: db/rollback/U4.6__request_comment_author_name.sql.
ALTER TABLE request_comment ADD COLUMN author_name character varying(110);

-- the member with the e-mail address of the account (ignoring case, like for new comments), else the name kept with the membership, else the
-- address of an account that still is a member
UPDATE request_comment SET author_name = COALESCE(
    (SELECT MIN(p.lastname || ', ' || p.firstname) FROM participant p JOIN auth_user u ON LOWER(u.username) = LOWER(p.email) WHERE u.id = request_comment.author_id),
    (SELECT MIN(COALESCE(m.display_name, CASE WHEN m.deleted_at IS NULL THEN u.username END))
        FROM tenant_membership m JOIN auth_user u ON u.id = m.user_id WHERE u.id = request_comment.author_id))
WHERE author_id IS NOT NULL;
