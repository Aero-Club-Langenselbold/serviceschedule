-- winch_rope.rope_position_id is now always where a rope (its launches, incidents, photos and remarks) belongs, also while
-- operations_setting.rope_positions_follow_direction: the operating direction only changes the name shown at a position.
-- Clubs whose positions follow the direction may never have set it; their ropes belong where they lie in the first
-- direction with assignments. Clubs that set it for any rope keep it.
UPDATE winch_rope SET rope_position_id = (
    SELECT assigned.rope_position_id FROM operations_direction_rope assigned
    WHERE assigned.rope_id = winch_rope.id AND assigned.direction_id = (
        SELECT direction.id FROM operations_direction direction
        WHERE direction.tenant_id = winch_rope.tenant_id
            AND EXISTS (SELECT 1 FROM operations_direction_rope used WHERE used.direction_id = direction.id)
        ORDER BY direction.position, direction.id LIMIT 1))
WHERE retirement_key = ''
    AND tenant_id IN (SELECT setting.tenant_id FROM operations_setting setting WHERE setting.rope_positions_follow_direction)
    AND tenant_id NOT IN (SELECT placed.tenant_id FROM winch_rope placed WHERE placed.retirement_key = '' AND placed.rope_position_id IS NOT NULL);
