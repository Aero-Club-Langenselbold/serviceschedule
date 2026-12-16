// The administration of the events: "Veranstaltungs-Admins" and administrators.
export default defineNuxtRouteMiddleware(() => {
    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canManageEvents } = storeToRefs(userStore)

    validate()

    if (isLoggedIn.value && user.value && !canManageEvents.value) {
        return navigateTo('/permission-denied')
    }
})
