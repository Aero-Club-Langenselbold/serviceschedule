// A kiosk session (e-mail + PIN on a shared tablet) only opens the maintenance and operations pages a plain member
// reaches, and of those only the areas of the operation chosen on the device; everything else leads to the start page
// of the operation. The kiosk start page is only for kiosk sessions.
export default defineNuxtRouteMiddleware((to) => {
    if (import.meta.server) {
        return
    }
    const userStore = useUserStore()
    userStore.validate()
    const { isKiosk, canUseWinch } = storeToRefs(userStore)
    const operation = useKioskOperation()

    if (isKiosk.value && !isKioskPath(to.path, operation.value)) {
        return navigateTo(kioskStartPath(operation.value, canUseWinch.value, useClubsStore().modules))
    }
    if (!isKiosk.value && to.path === KIOSK_HOME) {
        return navigateTo('/')
    }
})
