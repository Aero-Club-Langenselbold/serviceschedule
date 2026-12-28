import type { EventDetail } from '~/types/event'

// The administration of the events: "Veranstaltungs-Admins" and administrators, for an activity its organizers too.
export default defineNuxtRouteMiddleware(async (to) => {
    const userStore = useUserStore()
    const { validate } = userStore
    const { isLoggedIn, user, canManageEvents } = storeToRefs(userStore)

    validate()

    if (isLoggedIn.value && user.value && !canManageEvents.value) {
        // who organizes it is not in the session: ask the event itself
        const { data, error } = to.params.id ? await useAPI<EventDetail>(`/events/${to.params.id}`, { method: 'GET' }) : { data: { value: null }, error: { value: null } }
        // after a failed request the page tells what is wrong, except that the event may not exist for this user
        if (!data.value?.activity?.management && (!error.value || error.value.statusCode === 404)) {
            return navigateTo('/permission-denied')
        }
    }
})
