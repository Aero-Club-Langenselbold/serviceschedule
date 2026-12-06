// The member list (adding and importing members): schedule administrators and member administrators ("Mitglieder-Admin").
export default defineNuxtRouteMiddleware(() => {
    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canManageMembers } = storeToRefs(userStore)

    validate()

    if (isLoggedIn.value && user.value && !canManageMembers.value) {
        return navigateTo('/permission-denied')
    }
})
