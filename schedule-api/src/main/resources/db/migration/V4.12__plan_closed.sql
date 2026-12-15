-- A schedule administrator closed the plan: nothing about it changes any more.
ALTER TABLE plan ADD COLUMN closed boolean DEFAULT false NOT NULL;
