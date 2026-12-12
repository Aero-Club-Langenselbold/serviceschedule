// Admin access: local sign in of administrators with password and authenticator app, independent of Vereinsflieger.

export const ADMIN_PASSWORD_MIN_LENGTH = 12
// the backend stores BCrypt hashes, which only cover 72 bytes
const ADMIN_PASSWORD_MAX_BYTES = 72

export const isAdminPassword = (password: string) =>
  password.length >= ADMIN_PASSWORD_MIN_LENGTH && new TextEncoder().encode(password).length <= ADMIN_PASSWORD_MAX_BYTES

/** One-time codes as typed in: authenticator apps show them as "123 456". */
export const normalizeTotp = (code: string | number) => String(code).replace(/\s/g, '')
export const isTotp = (code: string | number) => /^\d{6}$/.test(normalizeTotp(code))

/** The link to pass on. The token is in the fragment, so it never reaches the logs of a web server. */
export const adminSetupUrl = (token: string) => `${window.location.origin}/login/setup#token=${encodeURIComponent(token)}`

export const adminSetupToken = (hash: string) => new URLSearchParams(hash.replace(/^#/, '')).get('token')
