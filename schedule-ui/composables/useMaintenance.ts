import type { Aircraft, Defect, DefectPriority, DefectStatus, DocumentLink, EquipmentCategory, InventoryItem, InventoryStockStatus, LogbookChangeAction, LogbookEntry, LogbookKind, SkillLevel, TaskStatus, TaskSummary, TaskTemplate } from '~/types/maintenance'

type BadgeColor = 'primary' | 'secondary' | 'success' | 'info' | 'warning' | 'error' | 'neutral'

export const EQUIPMENT_CATEGORIES: EquipmentCategory[] = ['AIRCRAFT', 'VEHICLE', 'OTHER']
const CATEGORY_ICONS: Record<EquipmentCategory, string> = { AIRCRAFT: 'i-lucide-plane', VEHICLE: 'i-lucide-truck', OTHER: 'i-lucide-cog' }
export const categoryIcon = (category: EquipmentCategory | null | undefined) => CATEGORY_ICONS[category ?? 'AIRCRAFT']

type Equipment = Pick<Aircraft, 'category' | 'type'>

/** A template applies to the aircraft/equipment of its category, of its types if it lists any (ignoring case, like the server). */
export const templateApplies = (template: Pick<TaskTemplate, 'category' | 'aircraftTypes'>, aircraft: Equipment) =>
    template.category === aircraft.category
    && (!template.aircraftTypes.length || template.aircraftTypes.some(type => type.toLowerCase() === aircraft.type.toLowerCase()))

/**
 * Items fit the aircraft/equipment of their category and types (none = every type); consumables without category fit
 * everything (spare parts always have one).
 */
export const itemFits = (item: Pick<InventoryItem, 'kind' | 'category' | 'aircraftTypes'>, aircraft: Equipment | null | undefined) =>
    (!item.category && item.kind !== 'SPARE_PART')
    || (!!aircraft && item.category === aircraft.category && (!item.aircraftTypes.length || item.aircraftTypes.includes(aircraft.type)))

/**
 * Compound material that does not work with another of the used items, as the backend checks it: every pair of
 * different items with links (compound material) has to be linked; items without any link fit everything, links are not
 * transitive. Returns the ids of the items of such pairs.
 */
export const incompatibleItems = (used: Pick<InventoryItem, 'id' | 'compatibleItemIds'>[]) => {
    const compound = used.filter((item, index) => item.compatibleItemIds.length && used.findIndex(other => other.id === item.id) === index)
    const result = new Set<string>()
    compound.forEach((one, index) => compound.slice(index + 1).forEach((other) => {
        if (!one.compatibleItemIds.includes(other.id) && !other.compatibleItemIds.includes(one.id)) {
            result.add(one.id)
            result.add(other.id)
        }
    }))
    return result
}

/** Sorts aircraft/equipment by category (in the order of EQUIPMENT_CATEGORIES), then by registration. */
export const byCategory = <T extends Pick<Aircraft, 'category' | 'registration'>>(list: T[]) => [...list].sort((a, b) =>
    EQUIPMENT_CATEGORIES.indexOf(a.category) - EQUIPMENT_CATEGORIES.indexOf(b.category) || a.registration.localeCompare(b.registration))

export const SKILL_LEVELS: SkillLevel[] = ['BEGINNER', 'EXPERIENCED', 'WORKSHOP_LEAD']
export const TASK_STATUSES: TaskStatus[] = ['OPEN', 'IN_PROGRESS', 'DONE']
export const DEFECT_PRIORITIES: DefectPriority[] = ['HIGH', 'NORMAL', 'LOW']
export const DURATIONS = [15, 30, 60, 90, 120, 180, 240, 480]

export const NO_SELECTION = 'none'

/** Fill levels of items counted as LEVEL, from full to empty. */
export const INVENTORY_LEVELS = [2, 1, 0] as const

/** Select items need a value: 0 stands for "no duration". */
export const toDuration = (minutes: number | null | undefined) => minutes ?? 0
export const fromDuration = (minutes: number) => minutes || null

/** One checklist step per line, blank lines dropped. */
export const splitLines = (text: string) => text.split('\n').map(line => line.trim()).filter(Boolean)

/** What a task still waits for; until it is done the task only goes back (the server refuses everything else with 409). */
export const openPrerequisites = (task: Pick<TaskSummary, 'prerequisites'>) => task.prerequisites.filter(other => other.status !== 'DONE')
export const isTaskBlocked = (task: Pick<TaskSummary, 'prerequisites'>) => openPrerequisites(task).length > 0

/** The task (or template) itself and every one that waits for it, also over several ones: none of them can be its prerequisite. */
export const tasksWaitingFor = (taskId: string, tasks: { id: string, prerequisites: { id: string }[] }[]) => {
    const waiting = new Set([taskId])
    // the set grows while it is walked through
    for (const id of waiting) {
        tasks.filter(task => task.prerequisites.some(other => other.id === id)).forEach(task => waiting.add(task.id))
    }
    return waiting
}

/** The same rule as the server: an http(s) address with a host name, https:// is added when missing. */
const WEBSITE = /^https?:\/\/[^\s/?#]+\.[^\s/?#]+(?:[/?#]\S*)?$/i
export const isWebsite = (address: string) => WEBSITE.test(/^https?:\/\//i.test(address) ? address : `https://${address}`)

/** A link to a document while editing it. */
export type DocumentDraft = { title: string, url: string }
export const toDocumentDrafts = (links: DocumentLink[] | null | undefined): DocumentDraft[] => (links ?? []).map(link => ({ title: link.title ?? '', url: link.url }))
/** A row with a name needs an address too, an empty row is fine (dropped when saving). */
export const isDocumentInvalid = ({ title, url }: DocumentDraft) => url.trim() ? !isWebsite(url.trim()) : !!title.trim()
export const documentsToSave = (links: DocumentDraft[]): DocumentLink[] =>
    links.filter(link => link.url.trim()).map(link => ({ title: link.title.trim() || null, url: link.url.trim() }))

const LEVEL_COLORS: Record<SkillLevel, BadgeColor> = { BEGINNER: 'success', EXPERIENCED: 'info', WORKSHOP_LEAD: 'secondary' }
const STATUS_COLORS: Record<TaskStatus, BadgeColor> = { OPEN: 'neutral', IN_PROGRESS: 'warning', DONE: 'success' }
const PRIORITY_COLORS: Record<DefectPriority, BadgeColor> = { HIGH: 'error', NORMAL: 'warning', LOW: 'info' }
const DEFECT_STATUS_COLORS: Record<DefectStatus | 'SIGNED', BadgeColor> = { OPEN: 'error', IN_PROGRESS: 'warning', DONE: 'success', REJECTED: 'neutral', SIGNED: 'primary' }
const STOCK_COLORS: Record<InventoryStockStatus, BadgeColor> = { OK: 'success', LOW: 'warning', EMPTY: 'error' }
const LOGBOOK_KIND_COLORS: Record<LogbookKind, BadgeColor> = { REPAIR: 'warning', MAINTENANCE: 'info', WINCH_BOOK: 'primary', CHANGE: 'neutral', INCIDENT: 'error', FLIGHT_OPS: 'success' }
const LOGBOOK_KIND_ICONS: Record<LogbookKind, string> = {
    REPAIR: 'i-lucide-wrench', MAINTENANCE: 'i-lucide-settings-2', WINCH_BOOK: 'i-lucide-truck', CHANGE: 'i-lucide-history', INCIDENT: 'i-lucide-siren', FLIGHT_OPS: 'i-lucide-plane-takeoff'
}

/** Labels, colors and formatting shared by the maintenance pages. */
export function useMaintenance() {
    const { t, locale } = useI18n()

    const categoryLabel = (category: EquipmentCategory) => t(`maintenance.categories.${category}`)
    const categoryItems = computed(() => EQUIPMENT_CATEGORIES.map(category => ({ label: categoryLabel(category), value: category, icon: categoryIcon(category) })))
    /** "Flugzeug · ASK 21, LS 8" or "Flugzeug · alle Muster" for templates and spare parts. */
    const appliesToLabel = (target: { category: EquipmentCategory | null, aircraftTypes: string[] }) =>
        `${categoryLabel(target.category ?? 'AIRCRAFT')} · ${target.aircraftTypes.length ? target.aircraftTypes.join(', ') : t('maintenance.templates.allTypes')}`
    /**
     * Select items of aircraft/equipment grouped by category (Nuxt UI renders an array of arrays as groups with a separator);
     * each group starts with a label row of its category.
     */
    const groupedAircraftItems = <T extends Pick<Aircraft, 'category' | 'registration'>, I>(list: T[], toItem: (aircraft: T) => I) => {
        const sorted = byCategory(list)
        return EQUIPMENT_CATEGORIES
            .map(category => sorted.filter(aircraft => aircraft.category === category))
            .filter(group => group.length)
            .map(group => [{ type: 'label' as const, label: t(`maintenance.categoryGroups.${group[0]!.category}`) }, ...group.map(toItem)])
    }

    const levelLabel = (level: SkillLevel) => t(`maintenance.level.${level}`)
    const statusLabel = (status: TaskStatus) => t(`maintenance.status.${status}`)
    const priorityLabel = (priority: DefectPriority) => t(`maintenance.priority.${priority}`)

    /** A signed off defect shows as such, whatever it was closed with. */
    const defectState = (defect: Pick<Defect, 'status' | 'signedAt'>): DefectStatus | 'SIGNED' => defect.signedAt ? 'SIGNED' : defect.status
    const defectStatusLabel = (defect: Pick<Defect, 'status' | 'signedAt'>) => t(`maintenance.defect.status.${defectState(defect)}`)
    const defectStatusColor = (defect: Pick<Defect, 'status' | 'signedAt'>) => DEFECT_STATUS_COLORS[defectState(defect)]
    const isDefectOpen = (defect: Pick<Defect, 'status'>) => defect.status === 'OPEN' || defect.status === 'IN_PROGRESS'

    const levelColor = (level: SkillLevel) => LEVEL_COLORS[level]
    const statusColor = (status: TaskStatus) => STATUS_COLORS[status]
    const priorityColor = (priority: DefectPriority) => PRIORITY_COLORS[priority]

    const formatDuration = (minutes: number | null | undefined) => {
        if (!minutes) {
            return ''
        }
        if (minutes < 60) {
            return t('maintenance.duration.minutes', { count: minutes })
        }
        const hours = minutes / 60
        return t('maintenance.duration.hours', { count: Number.isInteger(hours) ? hours : hours.toLocaleString(locale.value, { maximumFractionDigits: 1 }) })
    }

    // Dates without time come as YYYY-MM-DD and are shown as they are, without any time zone shift.
    const formatDay = (day: string | null | undefined) => {
        if (!day) {
            return ''
        }
        const [year, month, date] = day.split('-').map(Number)
        return new Date(year!, month! - 1, date!).toLocaleDateString(locale.value, { day: '2-digit', month: '2-digit', year: 'numeric' })
    }

    const formatWhen = (timestamp: string | null | undefined) => timestamp
        ? new Date(timestamp).toLocaleString(locale.value, { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' })
        : ''

    const stockColor = (status: InventoryStockStatus) => STOCK_COLORS[status]
    const levelName = (level: number) => t(`maintenance.inventory.levels.${level}`)
    const formatStock = (item: Pick<InventoryItem, 'counting' | 'quantity' | 'unit'>) => item.counting === 'LEVEL'
        ? levelName(item.quantity)
        : [item.quantity.toLocaleString(locale.value), item.unit].filter(Boolean).join(' ')

    const formatPeriod = (start: string | null | undefined, end: string | null | undefined) => `${formatDay(start)} – ${formatDay(end)}`

    const logbookKindColor = (kind: LogbookKind) => LOGBOOK_KIND_COLORS[kind]
    const logbookKindIcon = (kind: LogbookKind) => LOGBOOK_KIND_ICONS[kind]

    /** The title of an entry: its summary, for a record of a change what happened to which record. */
    const logbookTitle = (entry: Pick<LogbookEntry, 'summary' | 'change'> & { kind?: LogbookKind }) => {
        if (entry.kind === 'FLIGHT_OPS') {
            return t('maintenance.logbook.flightOpsTitle', { directions: entry.summary })
        }
        if (!entry.change) {
            return entry.summary
        }
        const name = entry.change.action.startsWith('CHECKLIST_') ? t(`operations.kind.${entry.summary}`) : entry.summary
        return t(`maintenance.logbook.changes.actions.${entry.change.action}`, { name })
    }

    /** A value of a line of a change in words (statuses, priorities, results); texts of the records as they are. */
    const logbookChangeValue = (action: LogbookChangeAction, field: string, value: string | null) => {
        if (value === null) {
            return null
        }
        switch (field) {
            case 'status': return action === 'TASK_DELETED' ? t(`maintenance.status.${value}`) : t(`maintenance.defect.status.${value}`)
            case 'priority': return t(`maintenance.priority.${value}`)
            case 'approvalRequired': return t(value === 'true' ? 'common.yes' : 'common.no')
            default: return value
        }
    }

    /** The result of an item of a checklist that was deleted with the record (checklist of today, task), null = not checked. */
    const logbookChangeResult = (action: LogbookChangeAction, result: string | null) => {
        if (result === null) {
            return t('maintenance.logbook.changes.unchecked')
        }
        return action === 'TASK_DELETED' ? t('maintenance.logbook.changes.done') : t(`operations.result.${result}`)
    }

    /** A change of the stock with sign and unit, e.g. "−3 Dosen" or "+2"; levels by name. */
    const formatChange = (item: Pick<InventoryItem, 'counting' | 'unit'>, change: number) => {
        const sign = change > 0 ? '+' : change < 0 ? '−' : '±'
        return [`${sign}${Math.abs(change).toLocaleString(locale.value)}`, item.counting === 'COUNT' ? item.unit : null].filter(Boolean).join(' ')
    }

    /** Share of ticked checklist steps in percent, rounded down so 100 % only shows when everything is done. */
    const progressPercent = (aircraft: { stepCount: number, stepDoneCount: number }) =>
        aircraft.stepCount ? Math.floor(aircraft.stepDoneCount * 100 / aircraft.stepCount) : 0

    // Select items need a value, 0 stands for "not specified" (see toDuration/fromDuration).
    const durationItems = computed(() => [
        { label: t('maintenance.duration.none'), value: 0 },
        ...DURATIONS.map(minutes => ({ label: formatDuration(minutes), value: minutes }))
    ])
    const levelItems = computed(() => SKILL_LEVELS.map(level => ({ label: levelLabel(level), value: level })))
    const priorityItems = computed(() => DEFECT_PRIORITIES.map(priority => ({ label: priorityLabel(priority), value: priority })))

    return {
        categoryLabel, categoryItems, appliesToLabel, groupedAircraftItems,
        defectStatusLabel, defectStatusColor, isDefectOpen,
        levelLabel, statusLabel, priorityLabel, levelColor, statusColor, priorityColor,
        stockColor, levelName, formatStock, formatChange, logbookKindColor, logbookKindIcon, logbookTitle, logbookChangeValue, logbookChangeResult, formatDuration, formatDay, formatPeriod, formatWhen, progressPercent, durationItems, levelItems, priorityItems
    }
}
