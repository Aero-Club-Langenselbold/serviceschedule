-- Settings of the winch book (one row): the equipment of the defect book that is the winch, so the winch book can
-- report defects of it and show its open ones. Deleting the equipment only unlinks it.
CREATE TABLE winch_book_setting (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    defect_aircraft_id character varying(36),
    CONSTRAINT winch_book_setting_pkey PRIMARY KEY (id),
    CONSTRAINT fk_winch_book_setting_aircraft FOREIGN KEY (defect_aircraft_id) REFERENCES maintenance_aircraft (id) ON DELETE SET NULL
);

INSERT INTO winch_book_setting (id, version, defect_aircraft_id) VALUES ('winch-book', 0, NULL);
