// The winch training (roles and overview): operations administrators and member administrators ("Mitglieder-Admin").
export default defineNuxtRouteMiddleware(() => {
    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canManageWinchTraining } = storeToRefs(userStore)

    validate()

    if (isLoggedIn.value && user.value && !canManageWinchTraining.value) {
        return navigateTo('/permission-denied')
    }
})
