export default defineNuxtRouteMiddleware((to) => {
    if (import.meta.server) {
        return
    }
    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn } = storeToRefs(userStore)

    validate()

    // redirect the user to the login screen if they're not authenticated, and back afterwards
    if (!isLoggedIn.value) {
        return navigateTo(loginPath(to.fullPath))
    }
})