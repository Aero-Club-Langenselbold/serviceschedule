import { defineStore } from 'pinia'

/** An active club as everybody may see it (`GET /public/tenants`); vfLogin: its members sign in through Vereinsflieger. */
export interface PublicClub {
  id: string
  slug: string
  name: string
  shortName: string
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
  // what the club of the session uses; null while unknown
  const modules = ref<string[] | null>(null)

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
    const { isLoggedIn, isKiosk, isImpersonating } = useUserStore()
    if (!isLoggedIn || isKiosk || isImpersonating) {
      own.value = []
      return
    }
    const { data, error } = await useAPI<OwnClub[]>('/auth/tenants', { method: 'GET' })
    own.value = !error.value && Array.isArray(data.value) ? data.value : []
  }

  async function fetchModules() {
    const { data, error } = await useAPI<{ modules: string[] }>('/tenant/current', { method: 'GET' })
    modules.value = !error.value && Array.isArray(data.value?.modules) ? data.value.modules : null
  }

  return { clubs, own, modules, several, current, fetchClubs, fetchOwn, fetchModules }
})
