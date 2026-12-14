/**
 * Pages of a module the club does not use stay closed (definePageMeta modules: one of them is enough). The modules of
 * the last visit may be outdated, so they are asked anew before a page is refused.
 */
export default defineNuxtRouteMiddleware(async (to) => {
    const wanted = to.meta.modules
    if (import.meta.server || !wanted?.length) {
        return
    }
    const userStore = useUserStore()
    userStore.validate()
    if (!userStore.isLoggedIn || userStore.isPlatformOnly) {
        return
    }
    const clubs = useClubsStore()
    await clubs.ensureProfile()
    if (!clubs.uses(...wanted)) {
        await clubs.fetchProfile()
        if (!clubs.uses(...wanted)) {
            return navigateTo(userStore.isKiosk ? KIOSK_HOME : '/permission-denied')
        }
    }
})
