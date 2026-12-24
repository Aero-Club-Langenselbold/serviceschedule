import type { ChecklistKind, ChecklistStatus, ChecklistSummary } from '~/types/operations'

type BadgeColor = 'primary' | 'secondary' | 'success' | 'info' | 'warning' | 'error' | 'neutral'

export const CHECKLIST_KINDS: ChecklistKind[] = ['START', 'END']
export const CHECKLIST_STATUSES: ChecklistStatus[] = ['IN_PROGRESS', 'SUBMITTED', 'APPROVED', 'COMPLETED']

const STATUS_COLORS: Record<ChecklistStatus, BadgeColor> = { IN_PROGRESS: 'warning', SUBMITTED: 'info', APPROVED: 'success', COMPLETED: 'success' }

/** How far the checklist of a day is: not started, in progress, waiting for approval or done (approved, or completed without approval). */
export type ChecklistState = 'NOT_STARTED' | 'IN_PROGRESS' | 'SUBMITTED' | 'DONE'

/** The state of today's checklist; null without template (nothing to do). */
export const checklistState = (hasTemplate: boolean, today: Pick<ChecklistSummary, 'status'> | null | undefined): ChecklistState | null => {
    if (!hasTemplate) {
        return null
    }
    if (!today) {
        return 'NOT_STARTED'
    }
    return today.status === 'APPROVED' || today.status === 'COMPLETED' ? 'DONE' : today.status
}

/** Background and border of a card by the state of its checklist: red, orange, blue, green. */
export const CHECKLIST_STATE_CLASSES: Record<ChecklistState | 'NONE', string> = {
    NONE: 'border-default bg-default',
    NOT_STARTED: 'border-error/40 bg-error/10',
    // the semantic warning colour is amber, which reads as yellow on a whole card
    IN_PROGRESS: 'border-orange-300 bg-orange-50',
    SUBMITTED: 'border-info/40 bg-info/10',
    DONE: 'border-success/40 bg-success/10'
}

/** The fixed link behind the QR code of an aircraft and kind; it always opens the checklist of the current day. */
export const todayPath = (aircraftId: string, kind: ChecklistKind) => `/operations/checklist/${aircraftId}/${kind.toLowerCase()}`

/** Route parameter (start/end) to kind, null for anything else. */
export const parseKind = (value: unknown): ChecklistKind | null => {
    const kind = String(value ?? '').toUpperCase()
    return kind === 'START' || kind === 'END' ? kind : null
}

/** Labels and colors shared by the operations checklist pages. */
export function useOperations() {
    const { t } = useI18n()

    const kindLabel = (kind: ChecklistKind) => t(`operations.kind.${kind}`)
    const statusLabel = (status: ChecklistStatus) => t(`operations.status.${status}`)
    const statusColor = (status: ChecklistStatus) => STATUS_COLORS[status]

    const kindItems = computed(() => CHECKLIST_KINDS.map(kind => ({ label: kindLabel(kind), value: kind })))
    const statusItems = computed(() => CHECKLIST_STATUSES.map(status => ({ label: statusLabel(status), value: status })))

    /** The absolute URL for the QR code, so a phone camera opens the page directly. */
    const todayUrl = (aircraftId: string, kind: ChecklistKind) => {
        const base = import.meta.client ? window.location.origin : ''
        return `${base}${useRuntimeConfig().app.baseURL.replace(/\/$/, '')}${todayPath(aircraftId, kind)}`
    }

    return { kindLabel, statusLabel, statusColor, kindItems, statusItems, todayUrl }
}
