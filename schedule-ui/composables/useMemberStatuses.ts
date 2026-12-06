import type { MemberStatus } from '~/types/memberStatus'
import type { DefaultAvailability } from '~/types/participant'

/** The key a member status is compared by, like the backend (`MemberStatus#key`): trimmed, spaces collapsed, lower case. */
export const memberStatusKey = (status: string | null | undefined) => (status ?? '').trim().replace(/\s+/g, ' ').toLowerCase()

/** Default answer of a member status, like the backend: statuses that are not set up default to "I cannot". */
export const statusDefaultAvailability = (statuses: MemberStatus[], status: string | null | undefined): DefaultAvailability => {
  const key = memberStatusKey(status)
  const configured = statuses.find(item => item.configured && memberStatusKey(item.name) === key)
  return configured?.defaultAvailable ? 'AVAILABLE' : 'UNAVAILABLE'
}
