// The archive of the checklists: operations administrators ("Betriebsadmin") and flight instructors (members with a
// service chosen for them in the operations settings). Asked anew on every visit, the services may have changed.
export default defineNuxtRouteMiddleware(async () => {
    const userStore = useUserStore()
    userStore.validate()
    const { isLoggedIn, user, canApproveChecklists } = storeToRefs(userStore)

    if (isLoggedIn.value && user.value) {
        await userStore.refreshOperationsAccess()
        if (!canApproveChecklists.value) {
            return navigateTo('/permission-denied')
        }
    }
})
