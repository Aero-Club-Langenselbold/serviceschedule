export default defineNuxtRouteMiddleware(() => {

    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canSeeStatistics } = storeToRefs(userStore)

    validate()

    // the statistics are for the administrators of any area; which evaluations they see depends on their rights
    if (isLoggedIn.value && user.value && !canSeeStatistics.value) {
        return navigateTo('/permission-denied')
    }
})
