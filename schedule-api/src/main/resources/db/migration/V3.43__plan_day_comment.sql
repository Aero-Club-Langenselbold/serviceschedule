-- Comments of schedule administrators on single days of a plan ("Kommentar zum Tag"), printed below the date in the
-- PDF of the plan, whose row is highlighted then. One comment per plan and day; it goes with the plan.
CREATE TABLE plan_day_comment (
    id           varchar(36)  NOT NULL,
    version      int4         DEFAULT 0 NOT NULL,
    plan_id      varchar(36)  NOT NULL,
    comment_date date         NOT NULL,
    comment      varchar(500) NOT NULL,
    CONSTRAINT pk_plan_day_comment PRIMARY KEY (id),
    CONSTRAINT fk_plan_day_comment_plan FOREIGN KEY (plan_id) REFERENCES plan (id) ON DELETE CASCADE,
    CONSTRAINT uk_plan_day_comment_plan_date UNIQUE (plan_id, comment_date)
);
