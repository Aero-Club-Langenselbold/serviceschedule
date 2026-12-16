export default defineNuxtPlugin((nuxtApp) => {
    const userStore = useUserStore()
    const { session } = storeToRefs(userStore)
    const config = useRuntimeConfig()

    const api = $fetch.create({
        baseURL: config.public.API_URL,
        onRequest({ request, options, error }) {
            if (session?.value?.token) {
                options.headers.set('Authorization', `Bearer ${session.value?.token}`)
            }
            // the language of the UI, not the one of the browser: texts from the backend (trophies) follow it
            const locale = (nuxtApp.$i18n as { locale?: Ref<string> } | undefined)?.locale?.value
            if (locale) {
                options.headers.set('Accept-Language', locale)
            }
        },
        onResponse({ request, options, response }) {
            // an action that changed something may have earned a trophy: the toaster checks at once
            const method = String(options.method ?? 'GET').toUpperCase()
            if (response.ok && method !== 'GET' && !String(request).startsWith('/achievements')) {
                nuxtApp.runWithContext(() => { useAchievementCheck().value++ })
            }
        },
        async onResponseError({ request, response }) {
            // the admin sign in reports wrong credentials on its own page
            const signedOut = response.status === 401 && !String(request).includes('/auth/admin/')
            // the membership ended or the club is disabled, unlike a 403 for a missing right
            const noAccess = response.status === 403 && response._data?.code === 'TENANT_ACCESS'
            if (signedOut || noAccess) {
                await nuxtApp.runWithContext(async () => {
                    const current = useRouter().currentRoute.value
                    // the page of the first start is not there yet
                    const from = current.matched.length ? current.fullPath : window.location.pathname + window.location.search
                    // a wrong password is a 401 too: the sign in pages stay as they are, with the way back
                    if (!isSignInPage(from)) {
                        // the next member at a shared tablet starts anew, not where the last one was
                        await navigateTo(userStore.isKiosk ? '/login' : loginPath(from))
                    }
                })
            }
        }
    })

    // Expose to useNuxtApp().$api
    return {
        provide: {
            api
        }
    }
})