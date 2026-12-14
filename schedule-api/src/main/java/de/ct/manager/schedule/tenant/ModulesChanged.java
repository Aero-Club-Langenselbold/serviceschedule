package de.ct.manager.schedule.tenant;

import java.util.Set;

/**
 * The modules of the current club changed. Listeners ({@code @EventListener}) run in the same transaction, after the new
 * modules are stored, and tidy up what belongs to them.
 */
public record ModulesChanged(Set<ClubModule> switchedOn, Set<ClubModule> switchedOff) {
}
