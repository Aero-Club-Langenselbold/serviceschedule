<template>
  <AppPage :title="event?.name ?? $t('events.single')" :description="description" :error-message="errorMessage" width="md" back="/events" :back-label="$t('events.title')">
    <template v-if="event" #actions>
      <UBadge v-if="event.activity?.cancelledAt" color="error" variant="subtle" size="lg" data-event-cancelled>{{ $t('events.activity.cancelled') }}</UBadge>
      <UBadge v-else :color="statusColor(event.status)" variant="subtle" size="lg" data-event-status>{{ statusLabel(event.status) }}</UBadge>
      <UButton v-if="canManageEvents || event.activity?.management" :to="`/events/${event.id}/manage`" color="neutral" variant="outline" icon="i-lucide-settings-2" :label="$t('events.manage')" data-manage-event />
    </template>

    <EventActivity v-if="event?.activity" :event="event" :own-session="own" @changed="event = $event" @reload="load" />

    <div v-else-if="event" class="space-y-6">
      <section v-if="part" class="rounded-xl border border-default bg-default p-4" data-participation>
        <div class="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div role="status">
            <h2 class="flex items-center gap-2 text-lg font-semibold text-highlighted">
              <UIcon :name="present ? 'i-lucide-circle-check' : 'i-lucide-log-out'" class="size-5" :class="present ? 'text-success' : 'text-muted'" />
              {{ heading }}
            </h2>
            <p class="mt-1 text-sm text-muted">
              {{ part.leftAt ? $t('events.part.leftAt', { time: formatInstant(part.leftAt, true) }) : $t('events.part.joinedAt', { time: formatInstant(part.joinedAt, true) }) }}
            </p>
          </div>
          <UButton v-if="present && own" color="neutral" variant="outline" icon="i-lucide-log-out" :label="$t('events.part.leave')" class="shrink-0" data-leave @click="leaveOpen = true" />
        </div>
        <p v-if="event.status === 'RUNNING'" class="mt-4 flex items-center gap-1.5 text-sm text-default" data-present-count>
          <UIcon name="i-lucide-users" class="size-4 text-muted" />{{ $t('events.part.present', part.present) }}
        </p>
        <UAlert class="mt-4" :color="mayVote ? 'success' : 'neutral'" variant="subtle" :icon="mayVote ? 'i-lucide-vote' : 'i-lucide-info'" :title="voting.title" :description="voting.text" data-voting-right />
      </section>

      <!-- also to come back after leaving -->
      <section v-if="!present" class="rounded-xl border border-default bg-default p-4" data-event-join>
        <template v-if="event.status === 'RUNNING'">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t(part ? 'events.part.again' : 'events.join.title') }}</h2>
          <p v-if="!event.joinFromList" class="mt-1 text-sm text-muted">{{ $t('events.join.codeHint') }}</p>
          <EventJoinForm class="mt-4" :from-list="event.joinFromList ? event.id : undefined" @joined="joined" />
        </template>
        <p v-else class="text-sm text-muted">{{ $t(event.status === 'ENDED' ? (part ? 'events.part.ended' : 'events.part.notThere') : 'events.part.notStarted') }}</p>
      </section>

      <EventMotions :event-id="event.id" :motions="motions" />
      <EventPolls v-if="part || polls.length" :event-id="event.id" :polls="polls" :motions="motions" :offset="offset" :change="change" :participant="present" :own-session="own" />

      <section v-if="details" class="rounded-xl border border-default bg-default p-4" data-event-description>
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.form.description') }}</h2>
        <p class="mt-2 text-sm whitespace-pre-line text-default wrap-anywhere">{{ details }}</p>
      </section>

      <p v-if="delayed && event.status !== 'ENDED'" class="text-sm text-muted" data-delayed>{{ $t('events.delayed') }}</p>
    </div>

    <UModal v-model:open="leaveOpen" :title="$t('events.part.leaveTitle')">
      <template #body>
        <p class="text-sm text-default">{{ $t(event?.joinFromList ? 'events.part.leaveText' : 'events.part.leaveTextCode') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="leaveOpen = false" />
          <UButton icon="i-lucide-log-out" :label="$t('events.part.leave')" :loading="leaving" data-confirm-leave @click="leave" />
        </div>
      </template>
    </UModal>
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/** One event for every member: a meeting is joined while it runs, then participants see more; an activity is answered. Follows the event live. */
const { t, locale } = useI18n()
const route = useRoute()
const toast = useToast()
const { canManageEvents, isImpersonating, isAsClub } = storeToRefs(useUserStore())
const { statusLabel, statusColor, formatPeriod, formatInstant } = useEvents()

definePageMeta({
  help: 'events/overview',
  modules: ['EVENTS'],
  middleware: ['authenticated']
})

const path = `/events/${route.params.id}`
const event = ref<EventDetail | null>(null)
useHelpTopic(() => event.value?.activity ? 'events/activities' : 'events/overview')
const errorMessage = ref<string | null>(null)
const leaveOpen = ref(false)
const leaving = ref(false)

const description = computed(() => event.value ? [formatPeriod(event.value), event.value.location].filter(Boolean).join(' · ') : undefined)
const part = computed(() => event.value?.participation ?? null)
const present = computed(() => !!part.value && !part.value.leftAt && event.value?.status === 'RUNNING')
const { polls, motions, offset, load: loadPolls, change } = usePolls(String(route.params.id))
const details = computed(() => part.value?.description ?? event.value?.management?.description)
// nobody leaves for somebody else either
const own = computed(() => !isImpersonating.value && !isAsClub.value)
const heading = computed(() => t(event.value?.status === 'ENDED' ? 'events.part.tookPart' : present.value ? 'events.part.title' : 'events.part.left'))

const mayVote = computed(() => part.value?.votingReason === 'ELIGIBLE' || !!part.value?.representsYouth)
const voting = computed(() => {
  const { votingReason, eligibleFrom, youthVote, youthRepresentative, representsYouth } = part.value!
  const youth = representsYouth ? t('events.part.youthYou') : undefined
  if (votingReason === 'ELIGIBLE') return { title: t('events.part.mayVote'), text: youth }
  if (representsYouth) return { title: t('events.part.mayVoteYouth'), text: t('events.part.youthOnly') }
  const reason = votingReason !== 'YOUTH' ? t(`events.part.reason.${votingReason}`, { date: formatDay(eligibleFrom, locale.value) })
    : youthVote === 'NONE' ? t('events.part.reason.YOUTH_NONE')
      : youthRepresentative ? t('events.part.reason.YOUTH', { name: youthRepresentative }) : t('events.part.reason.YOUTH_NOBODY')
  return { title: t('events.part.mayNotVote'), text: reason }
})

const load = async () => {
  const { data, error } = await useAPI<EventDetail>(path, { method: 'GET' })
  if (error.value || !data.value) {
    const gone = error.value?.statusCode === 404
    // what is shown stays while the network is away for a moment
    if (gone) event.value = null
    if (gone || !event.value) errorMessage.value = t(gone ? 'events.notFound' : 'events.loadError')
    return
  }
  errorMessage.value = null
  event.value = data.value
  // only participants and event administrators may see them
  if (part.value || data.value.management) await loadPolls()
}

// every device gets the signal at the same moment, so they do not all ask at once
let pending: ReturnType<typeof setTimeout> | undefined
const loadSoon = () => {
  pending ??= setTimeout(() => {
    pending = undefined
    load()
  }, Math.random() * 1000)
}
const { delayed, open } = useLiveChannel(`${path}/stream`, {
  refresh: loadSoon,
  onSignal: (name, data) => {
    if (name === 'event' || name === 'polls') loadSoon()
    if (name === 'attendance' && part.value) part.value.present = Number(data)
  }
})
onBeforeUnmount(() => clearTimeout(pending))

const joined = (changed: EventDetail) => {
  event.value = changed
  toast.add({ title: t('events.join.done'), icon: 'i-lucide-circle-check', color: 'primary' })
  // a code may be the one of another event
  if (changed.id !== route.params.id) {
    navigateTo(`/events/${changed.id}`)
    return
  }
  // participants hear more than other members
  open()
  loadPolls()
}

const leave = async () => {
  leaving.value = true
  const { data, error } = await useAPI<EventDetail>(`${path}/leave`, { method: 'POST' })
  leaving.value = false
  leaveOpen.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    loadSoon()
    return
  }
  event.value = data.value
}

onMounted(async () => {
  await load()
  // registrations of an activity may still be corrected afterwards
  if (event.value && (event.value.status !== 'ENDED' || event.value.activity)) open()
})
</script>
