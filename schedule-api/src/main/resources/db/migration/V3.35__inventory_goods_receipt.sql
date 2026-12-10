-- The stock of the inventory is no longer counted in the list but raised by goods receipts.
ALTER TABLE maintenance_inventory_history DROP CONSTRAINT maintenance_inventory_history_action;
ALTER TABLE maintenance_inventory_history ADD CONSTRAINT maintenance_inventory_history_action
    CHECK (action IN ('CREATED', 'UPDATED', 'COUNTED', 'LOGBOOK_CONSUMED', 'LOGBOOK_RETURNED',
        'TASK_CONSUMED', 'TASK_RETURNED', 'DEFECT_CONSUMED', 'DEFECT_RETURNED', 'WINCH_CONSUMED', 'WINCH_RETURNED', 'STOCKTAKEN', 'RECEIVED'));
