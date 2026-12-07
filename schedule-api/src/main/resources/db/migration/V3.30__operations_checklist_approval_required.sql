-- Operations checklists without approval: a template states whether an operations administrator has to approve its
-- checklists. Without approval a checklist is COMPLETED as soon as a member confirms it. Existing templates and
-- checklists keep the approval.

ALTER TABLE operations_checklist_template ADD COLUMN approval_required boolean DEFAULT TRUE NOT NULL;

-- the setting of the template when the checklist was confirmed (or started, while it is in progress)
ALTER TABLE operations_checklist ADD COLUMN approval_required boolean DEFAULT TRUE NOT NULL;

ALTER TABLE operations_checklist DROP CONSTRAINT operations_checklist_status;
ALTER TABLE operations_checklist ADD CONSTRAINT operations_checklist_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'APPROVED', 'COMPLETED'));
