import type { ClubModule } from '~/composables/useModules'
import type { AdminInvitation } from '~/types/admin-access'

/** A club as super administrators see it; administered: an administrator has signed in, from then on they invite others. */
export interface PlatformClub {
  id: string
  slug: string
  name: string
  shortName: string
  status: 'ACTIVE' | 'DISABLED' | 'DELETION_PENDING'
  administered: boolean
  /** only with DELETION_PENDING: from then on the club is deleted for good */
  deletionDueAt: string | null
  modules: ClubModule[]
}

/** How many members lose a right with the modules switched off; never who. */
export interface LostRight {
  permission: string
  members: number
}

/** creation: LOCKED until the installation is released for several clubs, ADMIN_SIGN_IN = only after the admin sign in. */
export interface PlatformClubList {
  clubs: PlatformClub[]
  creation: 'ALLOWED' | 'LOCKED' | 'ADMIN_SIGN_IN'
  /** null: deletions are only planned after the admin sign in */
  deletionGraceDays: number | null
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
  /** a single access while working as the club, only in the log of the club */
  method: string | null
  path: string | null
}
