import { findHelpTopic } from '~/help/topics'

// Without signing in only the topics about signing in (public: true) and the overview, which then lists just these.
// A limit of the user interface only: the texts are part of the build and hold nothing confidential.
export default defineNuxtRouteMiddleware((to) => {
    if (import.meta.server) {
        return
    }
    const userStore = useUserStore()
    userStore.validate()

    const id = [to.params.topic ?? []].flat().join('/')
    if (!userStore.isLoggedIn && id && !findHelpTopic('de', id)?.public) {
        return navigateTo(loginPath(to.fullPath))
    }
})
