-- Task categories get a colour, so cards of different categories are told apart on the board. Existing categories get
-- the colours in their order, as new ones would (TaskCategoryColor).
ALTER TABLE maintenance_task_category ADD COLUMN color varchar(20) DEFAULT 'BLUE' NOT NULL;

UPDATE maintenance_task_category SET color = CASE MOD(position, 12)
    WHEN 1 THEN 'ORANGE' WHEN 2 THEN 'EMERALD' WHEN 3 THEN 'VIOLET' WHEN 4 THEN 'AMBER' WHEN 5 THEN 'PINK'
    WHEN 6 THEN 'CYAN' WHEN 7 THEN 'RED' WHEN 8 THEN 'LIME' WHEN 9 THEN 'INDIGO' WHEN 10 THEN 'FUCHSIA' WHEN 11 THEN 'STONE'
    ELSE 'BLUE' END;

ALTER TABLE maintenance_task_category ADD CONSTRAINT maintenance_task_category_color_check
    CHECK (color IN ('BLUE', 'ORANGE', 'EMERALD', 'VIOLET', 'AMBER', 'PINK', 'CYAN', 'RED', 'LIME', 'INDIGO', 'FUCHSIA', 'STONE'));
