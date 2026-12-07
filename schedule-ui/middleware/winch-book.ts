// The winch book: winch drivers and winch book administrators only (the backend answers 403 for everybody else).
// Asked anew on every visit, the service of the winch drivers may have been granted or taken away meanwhile.
export default defineNuxtRouteMiddleware(async () => {
    const userStore = useUserStore()
    userStore.validate()
    const { isLoggedIn, user, isKiosk } = storeToRefs(userStore)

    if (isLoggedIn.value && user.value && !(await userStore.refreshWinchAccess())) {
        // a kiosk tablet shows its tiles with a hint why the winch book is missing
        return navigateTo(isKiosk.value ? KIOSK_HOME : '/permission-denied')
    }
})
