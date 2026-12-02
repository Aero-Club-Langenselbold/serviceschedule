// The trophy page exists only while the achievements feature is switched on (the backend answers 404 otherwise).
export default defineNuxtRouteMiddleware(async () => {
    const featureStore = useFeatureStore()
    if (!featureStore.isActive(ACHIEVEMENTS_FEATURE)) {
        // opened directly (reload, bookmark): app.vue may not have fetched the flags yet
        await featureStore.fetchFeatures()
    }
    if (!featureStore.isActive(ACHIEVEMENTS_FEATURE)) {
        return navigateTo('/')
    }
})
