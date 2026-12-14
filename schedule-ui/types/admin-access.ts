/** A new authenticator secret to scan or type in; `enrolment` goes back with the first code. */
export type AdminEnrolment = { enrolment: string, secret: string, uri: string }

/** What a one-time link is for; `changeable` false: it does not change the access of the account. */
export type AdminSetupInfo = { username: string, reset: boolean, changeable: boolean, enrolment: AdminEnrolment | null, tenantId?: string | null }

export type AdminAccessStatus = { eligible: boolean, configured: boolean, passwordRequired: boolean, encryptionAvailable: boolean }

/** The token is returned once and never again. */
export type AdminInvitation = { token: string, expiresAt: string }
