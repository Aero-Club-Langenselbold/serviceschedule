-- Classifications of defects (e.g. Lackschäden, Unklar, Piloteninfos), kept by maintenance administrators: choosing one
-- when reporting a defect presets its priority, which stays changeable. A defect has at most one; deleting a
-- classification keeps its defects without one. Row level security: V4.41 (PostgreSQL).
CREATE TABLE maintenance_defect_classification (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(100) NOT NULL,
    priority character varying(20) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT maintenance_defect_classification_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_defect_classification_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH')),
    CONSTRAINT maintenance_defect_classification_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_maintenance_defect_classification_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_defect_classification_tenant ON maintenance_defect_classification (tenant_id);

ALTER TABLE maintenance_defect ADD COLUMN classification_id character varying(36);
ALTER TABLE maintenance_defect ADD CONSTRAINT fk_maintenance_defect_classification
    FOREIGN KEY (classification_id) REFERENCES maintenance_defect_classification(id) ON DELETE SET NULL;
CREATE INDEX idx_maintenance_defect_classification ON maintenance_defect (classification_id);

-- every club starts with the three of the first one (new clubs: db/template/new-club.sql); the ids only have to be unique
INSERT INTO maintenance_defect_classification (id, version, tenant_id, name, priority, position)
    SELECT 'dc0-' || SUBSTRING(id, 5, 32), 0, id, 'Lackschäden', 'LOW', 0 FROM tenant;
INSERT INTO maintenance_defect_classification (id, version, tenant_id, name, priority, position)
    SELECT 'dc1-' || SUBSTRING(id, 5, 32), 0, id, 'Unklar', 'HIGH', 1 FROM tenant;
INSERT INTO maintenance_defect_classification (id, version, tenant_id, name, priority, position)
    SELECT 'dc2-' || SUBSTRING(id, 5, 32), 0, id, 'Piloteninfos', 'NORMAL', 2 FROM tenant;

-- the priority "very low" is gone: such defects become low
UPDATE maintenance_defect SET priority = 'LOW' WHERE priority = 'VERY_LOW';
ALTER TABLE maintenance_defect DROP CONSTRAINT maintenance_defect_priority;
ALTER TABLE maintenance_defect ADD CONSTRAINT maintenance_defect_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH'));
