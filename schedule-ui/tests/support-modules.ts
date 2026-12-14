import type { ClubModule } from '~/composables/useModules'

/** The club of the session uses only these modules; null: unknown again. */
export const useOnly = (...modules: ClubModule[]) => useClubsStore().setProfile({
  id: 't1', slug: 'club', name: 'Testclub', shortName: 'TC', primaryColor: null, logo: false, favicon: false, brandingVersion: 0, modules
})
export const forgetModules = () => useClubsStore().setProfile(null)
