/**
 * Changes the club of the session and starts the application anew at the path, so that no page or store keeps anything of the
 * former club. A club that is not `open` to the session has its own sign in, which then leads to the path.
 */
export function useClubChange() {
  const { t } = useI18n()
  const toast = useToast()
  const { logout, switchClub } = useUserStore()

  return async (club: { id: string, open: boolean }, path = '/') => {
    if (!club.open) {
      await logout()
      const redirect = signInReturn({ redirect: path })
      await navigateTo({ path: '/login', query: { club: club.id, ...(redirect && { redirect }) } })
      return
    }
    try {
      await switchClub(club.id)
    } catch {
      toast.add({ title: t('nav.clubError'), icon: 'i-lucide-bomb', color: 'error' })
      return
    }
    reloadNuxtApp({ path, force: true })
  }
}
