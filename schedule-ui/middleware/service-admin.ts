/** The services: schedule administrators, also in a club that only uses the winch book (they tell who drives the winch). */
export default defineNuxtRouteMiddleware(() => {
    const userStore = useUserStore()
    userStore.validate()

    if (userStore.isLoggedIn && userStore.user && !userStore.canManageServices) {
        return navigateTo('/permission-denied')
    }
})
