import type { HelpAudience } from '~/types/help'

/** Splits 'maintenance/defects#report' into topic and section. */
export function parseHelpTarget(target: string): { topic: string, anchor: string | null } {
  const [topic = '', anchor] = target.split('#')
  return { topic, anchor: anchor || null }
}

/**
 * The help next to the current page (components/help/panel.vue, rendered once by the default layout). A panel instead
 * of a new tab or a page change: what was typed into the page or dialog stays, and a kiosk tablet keeps a single tab
 * (a second one would stay signed in after signing out in the first). An empty topic shows the overview.
 */
export const useHelpPanel = () => useState('help-panel', () => ({ open: false, topic: '', anchor: null as string | null }))

// the topic of the visible part of a page that shows several (tabs), set by useHelpTopic
const useHelpOverride = () => useState<{ path: string, target: string } | null>('help-override', () => null)

/** For pages with tabs: the help topic of the tab shown, instead of the one in definePageMeta. */
export function useHelpTopic(target: () => string) {
  const override = useHelpOverride()
  const path = useRoute().path
  watchEffect(() => {
    override.value = { path, target: target() }
  })
}

/** The help topic of the current page ('' = overview). */
export function usePageHelp() {
  const route = useRoute()
  const override = useHelpOverride()
  return computed(() => override.value?.path === route.path ? override.value.target : (route.meta.help as string | undefined) ?? '')
}

/** Scrolls to a section of the help, again once the pictures above it have their height. */
export async function scrollToHelp(root: HTMLElement | null | undefined, id: string | null) {
  await nextTick()
  const scroll = () => ((id && root?.querySelector(`#${CSS.escape(id)}`)) || root)?.scrollIntoView({ block: 'start' })
  scroll()
  const pictures = [...root?.querySelectorAll('img') ?? []].filter(image => !image.complete)
  if (id && pictures.length) {
    await Promise.all(pictures.map(image => new Promise(resolve => {
      image.addEventListener('load', resolve, { once: true })
      image.addEventListener('error', resolve, { once: true })
    })))
    scroll()
  }
}

/** Whether the signed in user can use what a topic for this audience describes (reading is open to everybody). */
export function useHelpAudience() {
  const store = useUserStore()
  return (audience: HelpAudience): boolean => {
    switch (audience) {
      case 'member': return true
      case 'winch': return store.canUseWinch
      case 'schedule': return store.canManageSchedule
      case 'members': return store.canManageMembers
      case 'maintenance': return store.canManageMaintenance
      case 'checklists': return store.canManageChecklists
      case 'approval': return store.canApproveChecklists
      case 'operations': return store.canManageOperations
      case 'flight': return store.canRunFlightOperations
      case 'winchBook': return store.canManageWinch
      case 'training': return store.canManageWinchTraining
      case 'events': return store.canManageEvents
      case 'flightPreparation': return store.canManageFlightPreparation
      case 'alarm': return store.canManageAlarm
      case 'statistics': return store.canSeeStatistics
      case 'admin': return store.isAdmin
      case 'super': return store.isSuperAdmin
    }
  }
}
