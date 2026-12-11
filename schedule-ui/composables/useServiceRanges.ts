import type { ParticipantService } from '~/types/participantService'
import type { Service } from '~/types/service'

/** Highest minimum and maximum of services per plan (like the backend). */
export const SERVICE_RANGE_LIMIT = 99
export type ServiceRange = Pick<ParticipantService, 'minAssignments' | 'maxAssignments'>

/** Range of a service newly given to a member while the setting is not loaded (the backend falls back to it too). */
export const DEFAULT_SERVICE_RANGE: Readonly<ServiceRange> = Object.freeze({ minAssignments: 2, maxAssignments: 5 })

/**
 * The range a service newly given to a member starts with, set by schedule administrators in the settings of the
 * service plans (`GET /participant/service-range/defaults`, the same values the import uses). `load` fetches it anew.
 */
export const useServiceRangeDefaults = () => {
  const defaults = useState<ServiceRange>('serviceRangeDefaults', () => ({ ...DEFAULT_SERVICE_RANGE }))
  const load = async () => {
    const { data, error } = await useAPI<ServiceRange>('/participant/service-range/defaults', { method: 'GET' })
    if (!error.value && data.value && serviceRangeError(data.value.minAssignments, data.value.maxAssignments) === null) {
      defaults.value = { minAssignments: data.value.minAssignments, maxAssignments: data.value.maxAssignments ?? null }
    }
    return defaults.value
  }
  return { defaults, load }
}

/** A service of a member with the given (default) range. */
export const newParticipantService = (service: Service, range: ServiceRange = DEFAULT_SERVICE_RANGE): ParticipantService => ({
  participant: null,
  service,
  minAssignments: range.minAssignments,
  maxAssignments: range.maxAssignments
})

/** 0/0: assigned only on the dates the member asked for it. */
export const isOnlyOnRequest = (ps: Pick<ParticipantService, 'maxAssignments'>) => ps.maxAssignments === 0

export type ServiceRangeError = 'invalidNumber' | 'tooHigh' | 'minAboveMax'

/** Why a range is not valid (`0 ≤ min ≤ max ≤ 99`, no maximum = no limit), `null` if it is. */
export const serviceRangeError = (min: number | null | undefined, max: number | null | undefined): ServiceRangeError | null => {
  if (min === null || min === undefined || !Number.isInteger(min) || min < 0 || (max !== null && max !== undefined && (!Number.isInteger(max) || max < 0))) {
    return 'invalidNumber'
  }
  if (min > SERVICE_RANGE_LIMIT || (max !== null && max !== undefined && max > SERVICE_RANGE_LIMIT)) {
    return 'tooHigh'
  }
  if (max !== null && max !== undefined && min > max) {
    return 'minAboveMax'
  }
  return null
}

/** Text of a typed number: empty = `null`, anything but digits = `NaN` (shown as an error). */
export const parseRangeInput = (value: string | number | null | undefined): number | null => {
  const text = String(value ?? '').trim()
  if (text === '') {
    return null
  }
  return /^\d+$/.test(text) ? Number(text) : Number.NaN
}

/** The range for people: "only on request", "3–5", "3", "at least 2", "no limit". */
export const formatServiceRange = (ps: Pick<ParticipantService, 'minAssignments' | 'maxAssignments'>, t: (key: string, params?: Record<string, unknown>) => string) => {
  if (isOnlyOnRequest(ps)) {
    return t('participants.range.onlyOnRequest')
  }
  if (ps.maxAssignments === null || ps.maxAssignments === undefined) {
    return ps.minAssignments > 0 ? t('participants.range.atLeast', { min: ps.minAssignments }) : t('participants.range.unlimited')
  }
  if (ps.minAssignments === ps.maxAssignments) {
    return t('participants.range.exactly', { count: ps.minAssignments })
  }
  return t('participants.range.between', { min: ps.minAssignments, max: ps.maxAssignments })
}

/** Whether every service of a member has a valid range (the forms refuse to save otherwise). */
export const participantServicesValid = (services: ParticipantService[] | null | undefined) =>
  (services ?? []).every(ps => serviceRangeError(ps.minAssignments, ps.maxAssignments) === null)
