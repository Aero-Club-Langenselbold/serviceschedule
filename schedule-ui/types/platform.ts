import type { AdminInvitation } from '~/types/admin-access'

/** A club as super administrators see it; administered: an administrator has signed in, from then on they invite others. */
export interface PlatformClub {
  id: string
  slug: string
  name: string
  shortName: string
  status: 'ACTIVE' | 'DISABLED' | 'DELETION_PENDING'
  administered: boolean
}

/** creation: LOCKED until the installation is released for several clubs, ADMIN_SIGN_IN = only after the admin sign in. */
export interface PlatformClubList {
  clubs: PlatformClub[]
  creation: 'ALLOWED' | 'LOCKED' | 'ADMIN_SIGN_IN'
}

/** invitation null: the caller is the administrator and has their access already. */
export interface AdministratorInvited {
  clubs: PlatformClubList
  invitation: AdminInvitation | null
}

export interface SuperAdmin {
  id: string
  username: string
  name: string | null
  adminAccess: boolean
}

/** action is translated (platform.log.actions.*) */
export interface PlatformLogEntry {
  id: string
  createdAt: string
  action: string
  actor: string
  clubName: string | null
  details: string | null
}
