import type { ClubBranding, ClubProfile } from '~/stores/clubs'

// How the club presents itself: its primary colour, logo, favicon and name. Without them the ones delivered with the application.

/** The colours a club may choose (as in the backend, ClubProfile.COLORS), all with readable contrasts. */
export const CLUB_COLORS = ['red', 'orange', 'green', 'emerald', 'teal', 'cyan', 'sky', 'blue', 'indigo', 'violet', 'purple', 'fuchsia', 'pink', 'rose'] as const
export const DEFAULT_CLUB_COLOR = 'teal'

const PROFILE_KEY = 'clubProfile'

/** The address of a picture of the club; null: it has none of its own. */
export function clubPictureUrl(club: ClubBranding | null, picture: 'logo' | 'favicon'): string | null {
  return club?.[picture]
    ? `${useRuntimeConfig().public.API_URL.replace(/\/$/, '')}/public/tenants/${club.slug}/branding/${picture}?v=${club.brandingVersion}`
    : null
}

export function rememberedProfile(club: string | null): ClubProfile | null {
  try {
    const stored = JSON.parse(localStorage.getItem(PROFILE_KEY) ?? 'null')
    return club && stored?.id === club ? stored : null
  } catch {
    return null
  }
}

export function rememberProfile(profile: ClubProfile | null) {
  try {
    if (profile) {
      localStorage.setItem(PROFILE_KEY, JSON.stringify(profile))
    } else {
      localStorage.removeItem(PROFILE_KEY)
    }
  } catch {
    // private mode or blocked storage: the colours just come a moment later
  }
}

/** Shows the application in the colours and with the name of the club; once, in app.vue. */
export function useClubBranding() {
  const { t } = useI18n()
  const clubs = useClubsStore()
  const { branding } = storeToRefs(clubs)
  const { session } = storeToRefs(useUserStore())
  const appConfig = useAppConfig()

  watch(() => session.value?.token, token => token ? clubs.fetchProfile() : undefined, { immediate: true })
  watch(() => branding.value?.primaryColor, (color) => {
    appConfig.ui.colors.primary = CLUB_COLORS.find(item => item === color) ?? DEFAULT_CLUB_COLOR
  }, { immediate: true })
  useHead({
    // the same for every page: what AppPage and the pages without it name, the club and the application
    titleTemplate: computed(() => {
      const club = branding.value?.shortName
      return (page?: string | null) => [page, club, t('app.shortName')].filter(Boolean).join(' · ')
    }),
    link: computed(() => [{ key: 'favicon', rel: 'icon', href: clubPictureUrl(branding.value, 'favicon') ?? '/favicon.ico' }])
  })
}
