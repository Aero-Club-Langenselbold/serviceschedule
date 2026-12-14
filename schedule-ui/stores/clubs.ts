import { defineStore } from 'pinia'
import type { ClubModule } from '~/composables/useModules'

/** How a club presents itself; brandingVersion changes with it, so the cached pictures are loaded anew. */
export interface ClubBranding {
  id: string
  slug: string
  name: string
  shortName: string
  primaryColor: string | null
  logo: boolean
  favicon: boolean
  brandingVersion: number
}

/** The club of the session (`GET /tenant/current`); modules: what it uses. */
export interface ClubProfile extends ClubBranding {
  modules: string[]
}

/** An active club as everybody may see it (`GET /public/tenants`); vfLogin: its members sign in through Vereinsflieger. */
export interface PublicClub extends ClubBranding {
  vfLogin: boolean
}

/** A club of the signed in account; open: the session may change to it, otherwise it needs its own sign in. */
export interface OwnClub {
  id: string
  slug: string
  name: string
  shortName: string
  current: boolean
  open: boolean
}

/**
 * The clubs that share the installation. Everything about choosing one only shows up with several of them: with a single
 * club nobody is asked for it.
 */
export const useClubsStore = defineStore('clubs', () => {
  const clubs = ref<PublicClub[]>([])
  const own = ref<OwnClub[]>([])
  // the club of the session; null while unknown and without one
  const profile = ref<ClubProfile | null>(null)
  const modules = computed(() => profile.value?.modules ?? null)
  /** Whether the club of the session uses one of the modules; also while they are unknown, the backend decides anyway. */
  const uses = (...wanted: ClubModule[]) => usesOneOf(modules.value, wanted)
  // the club chosen on a page before the sign in
  const chosen = ref<string | null>(null)

  /** Whose colour and pictures are shown: the club of the session, before the sign in the only or the chosen one. */
  const branding = computed<ClubBranding | null>(() => useUserStore().isLoggedIn ? profile.value
    : clubs.value.length === 1 ? clubs.value[0]! : clubs.value.find(club => club.id === chosen.value) ?? null)

  const several = computed(() => clubs.value.length > 1)
  const current = computed(() => own.value.find(club => club.current) ?? null)

  /** The clubs to sign in to. A failed request counts as a single club, for which the backend needs no name. */
  async function fetchClubs() {
    const { data, error } = await useAPI<PublicClub[]>('/public/tenants', { method: 'GET' })
    if (!error.value) {
      clubs.value = Array.isArray(data.value) ? data.value : []
    }
  }

  /** The clubs to change between: not in kiosk sessions and not while working as somebody else. */
  async function fetchOwn() {
    const { isLoggedIn, isKiosk, isImpersonating, isAsClub } = useUserStore()
    if (!isLoggedIn || isKiosk || isImpersonating || isAsClub) {
      own.value = []
      return
    }
    const { data, error } = await useAPI<OwnClub[]>('/auth/tenants', { method: 'GET' })
    own.value = !error.value && Array.isArray(data.value) ? data.value : []
  }

  /** Makes sure that the profile is the one of the club of the session, remembered or asked for. */
  async function ensureProfile() {
    const club = clubOfToken(useUserStore().session?.token)
    if (!club || profile.value?.id === club) {
      return
    }
    profile.value = rememberedProfile(club)
    if (!profile.value) {
      await fetchProfile()
    }
  }

  /** Until the answer is there the one of the last time is shown, so the colours do not change at every start. */
  async function fetchProfile() {
    const club = clubOfToken(useUserStore().session?.token)
    if (profile.value?.id !== club) {
      profile.value = rememberedProfile(club)
    }
    const { data, error } = await useAPI<ClubProfile>('/tenant/current', { method: 'GET' })
    setProfile(!error.value && data.value ? data.value : null)
  }

  function setProfile(value: ClubProfile | null) {
    profile.value = value
    rememberProfile(value)
  }

  return { clubs, own, profile, modules, uses, chosen, branding, several, current, fetchClubs, fetchOwn, fetchProfile, ensureProfile, setProfile }
})
