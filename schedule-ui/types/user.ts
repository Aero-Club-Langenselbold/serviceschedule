type UserOverview = {
    id: string
    username: string
    fullname: string | null
    roles: string[]
    permissions: string[]
    /** added by the club, not signed in yet */
    pending: boolean
}

export type { UserOverview }
