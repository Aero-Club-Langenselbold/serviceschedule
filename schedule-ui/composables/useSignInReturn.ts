// Whoever opens a page without a session (a QR code, a link, an expired token) signs in and lands there again instead of on
// the home page. The way back travels as a query parameter, so it survives a reload and the change between the sign in pages.

/** The pages on the way in; none of them is a place to come back to. */
const SIGN_IN_PAGES = /^\/(login|register)([/?#]|$)/
export const isSignInPage = (path: string) => SIGN_IN_PAGES.test(path)

const single = (value: unknown) => Array.isArray(value) ? value[0] : value

/**
 * The page to come back to, from the query of a sign in page; null without one. The parameter may come from anybody, so
 * only paths of the application itself count, never an address elsewhere ("//example.org", "/\example.org").
 */
export function signInReturn(query: Record<string, unknown> | undefined): string | null {
  const wanted = single(query?.redirect)
  if (typeof wanted !== 'string' || !wanted.startsWith('/')) {
    return null
  }
  try {
    const url = new URL(wanted, window.location.origin)
    if (url.origin !== window.location.origin || url.pathname.startsWith('//') || url.pathname === '/' || isSignInPage(url.pathname)) {
      return null
    }
    return url.pathname + url.search + url.hash
  } catch {
    return null
  }
}

/** The login page that leads back to the path afterwards. */
export function loginPath(from: string | undefined) {
  const redirect = signInReturn({ redirect: from })
  return redirect ? { path: '/login', query: { redirect } } : '/login'
}

/** Another sign in page (admin sign in, registration and back), keeping the way back. */
export function signInPath(path: string, query: Record<string, unknown>) {
  const redirect = signInReturn(query)
  return redirect ? { path, query: { redirect } } : path
}

/** Where a session starts after signing in: where it came from as far as it gets there, else its usual start page. */
export function afterSignIn(query: Record<string, unknown>): string {
  const redirect = signInReturn(query)
  const { isKiosk, isPlatformOnly, canUseWinch } = useUserStore()
  const path = redirect?.split(/[?#]/)[0] ?? ''
  if (isKiosk) {
    const operation = useKioskOperation().value
    return redirect && isKioskPath(path, operation) ? redirect : kioskStartPath(operation, canUseWinch, useClubsStore().modules)
  }
  // without a club there is only the platform
  return redirect && (!isPlatformOnly || /^\/platform(\/|$)/.test(path)) ? redirect : '/'
}

/** The club to sign in to: the one named by the sign in page itself or by the page to come back to (QR code of an event). */
export function wantedClub(query: Record<string, unknown>): string | null {
  const named = single(query.club)
  if (typeof named === 'string' && named) {
    return named
  }
  const redirect = signInReturn(query)
  return redirect ? new URL(redirect, window.location.origin).searchParams.get('club') : null
}
