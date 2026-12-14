/** The pages of the platform: only sessions that carry the role, see stores/user.ts isSuperAdmin. */
export default defineNuxtRouteMiddleware(() => {
    const userStore = useUserStore()
    userStore.validate()

    if (userStore.isLoggedIn && !userStore.isSuperAdmin) {
        return navigateTo('/permission-denied')
    }
})
