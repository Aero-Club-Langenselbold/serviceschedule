// What a club uses (backend: tenant.ClubModule). The backend answers 404 for everything of a module the club does not
// use; the UI hides it: pages name their modules in definePageMeta (middleware/modules.global.ts), rights only count
// with a module they are for (stores/user.ts), everything else asks useClubsStore().uses(…).

export const CLUB_MODULES = ['SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'CHECKLISTS', 'WINCH', 'EVENTS', 'FLIGHT_PREPARATION', 'ALARM', 'STATISTICS', 'ACHIEVEMENTS'] as const
export type ClubModule = typeof CLUB_MODULES[number]

/**
 * The equipment (aircraft, vehicles, the winch) is shared by these modules, one is enough. The logbook is no module: every
 * club with one of them has it (backend: ClubModule.EQUIPMENT).
 */
export const EQUIPMENT_MODULES: ClubModule[] = ['MAINTENANCE', 'DEFECTS', 'CHECKLISTS', 'WINCH']

/** The services of the members: for the plans, and to tell who drives the winch. */
export const SERVICE_MODULES: ClubModule[] = ['SCHEDULE', 'WINCH']

/** Whether one of the wanted modules is there; everything counts as there while the modules are unknown. */
export const usesOneOf = (modules: readonly string[] | null | undefined, wanted: readonly string[]) =>
  !modules || !wanted.length || wanted.some(module => modules.includes(module))

/**
 * The page of the equipment: the maintenance boards or, without the module MAINTENANCE, only the list of the aircraft
 * and other equipment, which is there for those who keep it. `to` is undefined where there is nothing to open.
 */
export function useEquipmentPage() {
  const { t } = useI18n()
  const { uses } = useClubsStore()
  const { canManageAircraft } = storeToRefs(useUserStore())
  const to = computed(() => uses('MAINTENANCE') || canManageAircraft.value ? '/maintenance' : undefined)
  const label = computed(() => t(uses('MAINTENANCE') ? 'nav.maintenance.overview' : 'nav.maintenance.equipment'))
  return { to, label }
}
