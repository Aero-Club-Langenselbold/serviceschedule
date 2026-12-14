// The club somebody signs in to. The session belongs to one club (claim "tenant" of the token); the last one is kept on
// the device and preselected at the next sign in, also on a kiosk tablet.

const LAST_CLUB_KEY = 'club'

/** The id of the club a session belongs to; null without one (super administrators) or for an unreadable token. */
export function clubOfToken(token: string | null | undefined): string | null {
  try {
    const payload = token!.split('.')[1]!.replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(payload)).tenant || null
  } catch {
    return null
  }
}

/** The club of the last sign in on this device. */
export function lastClub(): string | null {
  try {
    return import.meta.client ? localStorage.getItem(LAST_CLUB_KEY) : null
  } catch {
    return null
  }
}

export function rememberClub(id: string | null) {
  try {
    if (import.meta.client && id) {
      localStorage.setItem(LAST_CLUB_KEY, id)
    }
  } catch {
    // private mode or blocked storage: the choice is just not remembered
  }
}

/** The request options naming the club to sign in to; nothing without one, then the backend takes the only club. */
export const clubQuery = (club: string | null | undefined) => club ? { query: { tenant: club } } : {}
