export default defineNuxtRouteMiddleware(() => {

    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canSeeSettings } = storeToRefs(userStore)

    validate()

    // the settings are for administrators (platform), schedule administrators (service plans), maintenance/operations
    // administrators (winch book), event and flight preparation administrators; which tabs they see depends on their rights
    if (isLoggedIn.value && user.value && !canSeeSettings.value) {
        return navigateTo('/permission-denied')
    }
})
