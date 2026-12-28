<template>
  <AppPage :title="event?.name ?? $t('events.manageTitle')" :description="description" :error-message="errorMessage" width="md" back="/events" :back-label="$t('events.title')">
    <template v-if="event" #actions>
      <UButton :to="`/events/${event.id}`" color="neutral" variant="outline" icon="i-lucide-eye" :label="$t('events.memberView')" data-member-view />
      <UButton v-if="event.activity" :to="`/events/${event.id}/board`" icon="i-lucide-square-kanban" :label="$t('events.board.open')" data-open-board />
      <UButton v-if="event.activity || event.status !== 'ENDED'" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('common.edit')" data-edit-event @click="formOpen = true" />
      <ConfirmationDialog
        v-if="deletable" variant="outline" color="error" icon="i-lucide-trash-2" :loading="deleting" :button-label="$t('common.delete')" button-class=""
        :tooltip="$t('common.delete')" :modal-title="$t(event.activity ? 'events.activity.deleteConfirm' : `events.${deleteQuestion}`, { name: event.name })"
        :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="remove"
      />
    </template>

    <EventActivityManager v-if="event?.activity?.management" :event="event" @changed="event = $event" @reload="load" />

    <div v-else-if="event?.management" class="space-y-6">
      <section class="rounded-xl border border-default bg-default p-4" data-event-progress>
        <ol class="flex flex-wrap items-center gap-2" :aria-label="$t('events.progress')">
          <li v-for="(status, index) in EVENT_STATUSES" :key="status" class="flex items-center gap-2" :aria-current="status === event.status ? 'step' : undefined">
            <UIcon v-if="index" name="i-lucide-chevron-right" class="size-4 text-dimmed" />
            <UBadge :color="status === event.status ? 'primary' : 'neutral'" :variant="status === event.status ? 'solid' : 'outline'">{{ statusLabel(status) }}</UBadge>
          </li>
        </ol>
        <div class="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div class="text-sm text-muted">
            <p>{{ $t(`events.statusHint.${event.status}`) }}</p>
            <p v-if="event.management.startedAt" class="mt-1" data-event-times>
              {{ $t('events.startedAt', { time: formatInstant(event.management.startedAt) }) }}<template v-if="event.management.endedAt">
                · {{ $t('events.endedAt', { time: formatInstant(event.management.endedAt) }) }}</template>
            </p>
          </div>
          <UButton v-if="step" :icon="step.icon" :label="$t(`events.steps.${step.action}.button`)" class="shrink-0" data-event-step @click="stepOpen = true" />
        </div>
      </section>

      <EventProtocol v-if="event.status === 'ENDED'" :event="event" @saved="event = $event" />

      <template v-if="event.status !== 'ENDED'">
        <UAlert v-if="event.management.noVotingStatus" icon="i-lucide-triangle-alert" color="warning" variant="subtle" :title="$t('events.noVotingStatus')" data-no-voting-status>
          <template #description>
            {{ $t('events.noVotingStatusHint') }} <ULink to="/settings?tab=events" class="underline">{{ $t('events.openSettings') }}</ULink>
          </template>
        </UAlert>
        <UAlert v-if="event.management.noPrivacyUrl" icon="i-lucide-triangle-alert" color="warning" variant="subtle" :title="$t('events.noPrivacyUrl')" data-no-privacy-url>
          <template #description>
            {{ $t('events.noPrivacyUrlHint') }} <ULink to="/settings?tab=events&section=eventData" class="underline">{{ $t('events.openSettings') }}</ULink>
          </template>
        </UAlert>
      </template>

      <EventJoinCode v-if="event.status !== 'ENDED'" :event="event" @saved="event = $event" />
      <EventMotionManager :event="event" :motions="motions" :change-motion="changeMotion" :create-motion="createMotion" :upload-motion-file="uploadMotionFile" />
      <EventPollManager :event="event" :polls="polls" :motions="motions" :offset="offset" :change="change" :quorum-missing="attendance?.quorumMissing" />
      <EventAttendance ref="attendance" :event="event" :poll-open="openPolls > 0" />
      <p v-if="delayed && event.status === 'RUNNING'" class="text-sm text-muted" data-delayed>{{ $t('events.delayed') }}</p>

      <section class="rounded-xl border border-default bg-default p-4" data-event-details>
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.details') }}</h2>
        <dl class="mt-4 grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt class="text-muted">{{ $t('events.form.joinMode') }}</dt>
            <dd class="text-default">{{ $t(`events.joinMode.${event.management.joinMode}`) }}</dd>
          </div>
          <div data-event-quorum>
            <dt class="text-muted">{{ $t('events.form.quorum') }}</dt>
            <dd class="text-default">
              {{ quorum }}
              <span class="block text-muted">{{ $t('events.votes', event.management.votes) }}</span>
            </dd>
          </div>
          <div class="sm:col-span-2">
            <dt class="text-muted">{{ $t('events.form.description') }}</dt>
            <dd class="whitespace-pre-line text-default wrap-anywhere">{{ event.management.description ?? '–' }}</dd>
          </div>
        </dl>
      </section>

      <EventMinutesForm ref="minutes" :event="event" @saved="event = $event" @conflict="load" />
      <EventProtocol v-if="event.status !== 'ENDED'" :event="event" />
    </div>

    <EventForm v-if="event" v-model:open="formOpen" :event="event" @saved="saved" />

    <UModal v-if="step && event" v-model:open="stepOpen" :title="$t(`events.steps.${step.action}.title`)" :description="event.name">
      <template #body>
        <UAlert
          v-if="step.action === 'end' && resultsMissing" color="warning" variant="subtle" icon="i-lucide-hand" :title="$t('events.steps.end.resultsMissing')" :description="$t('events.steps.end.resultsMissingHint')"
          data-results-missing
        />
        <template v-else>
          <p class="text-sm text-default">{{ $t(`events.steps.${step.action}.text`) }}</p>
          <p v-if="step.action === 'end' && openPolls" class="mt-2 text-sm text-default" data-closes-polls>{{ $t('events.steps.end.openPolls', openPolls) }}</p>
        </template>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="stepOpen = false" />
          <UButton :icon="step.icon" :label="$t(`events.steps.${step.action}.button`)" :loading="stepping" :disabled="step.action === 'end' && resultsMissing" data-confirm-step @click="takeStep" />
        </div>
      </template>
    </UModal>
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/**
 * Management of one event, followed live. A meeting: its way from planned to ended, code, attendance, details and what the minutes
 * need; for event administrators. An activity: organizers and registrations, also for its organizers.
 */
const { t } = useI18n()
const route = useRoute()
const toast = useToast()
const { statusLabel, formatPeriod, formatInstant } = useEvents()
const { canManageEvents } = storeToRefs(useUserStore())

definePageMeta({
  help: 'events/manage',
  modules: ['EVENTS'],
  middleware: ['authenticated', 'event-admin']
})

const path = `/events/${route.params.id}`
const event = ref<EventDetail | null>(null)
useHelpTopic(() => event.value?.activity ? 'events/activity-manage' : 'events/manage')
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)
const stepOpen = ref(false)
const stepping = ref(false)
const deleting = ref(false)
const attendance = ref<{ load: () => Promise<void>, quorumMissing: boolean } | null>(null)
const minutes = ref<{ saveIfDirty: () => Promise<boolean> } | null>(null)

const { polls, motions, offset, load: loadPolls, change, changeMotion, createMotion, uploadMotionFile } = usePolls(String(route.params.id))
const openPolls = computed(() => polls.value.filter(poll => poll.status === 'OPEN').length)
const resultsMissing = computed(() => polls.value.some(needsExternalVotes))
// once a poll was opened nobody can be removed from the attendance any more
watch(() => polls.value.some(poll => poll.status !== 'DRAFT'), () => { attendance.value?.load() })

const description = computed(() => event.value ? [formatPeriod(event.value), event.value.location].filter(Boolean).join(' · ') : undefined)

// organizers do not delete; an activity that is taking place is cancelled first
const deletable = computed(() => canManageEvents.value && (event.value?.status !== 'RUNNING' || !!event.value.activity?.cancelledAt))

const deleteQuestion = computed(() => {
  if (event.value?.status !== 'ENDED') return 'deleteConfirm'
  const { protocolSavedAt, protocolWaivedAt } = event.value.management!
  return protocolSavedAt ?? protocolWaivedAt ? 'deleteEndedConfirm' : 'deleteUnsavedConfirm'
})

const quorum = computed(() => {
  const { quorumType, quorumValue, quorum: needed } = event.value!.management!
  if (!quorumType) return t('events.noQuorum')
  return quorumType === 'PERCENT' ? t('events.quorumPercent', { percent: quorumValue }, needed!) : t('events.quorumCount', needed!)
})

/** What comes next; an ended event has nothing left. */
const step = computed(() => {
  if (event.value?.activity) return null
  switch (event.value?.status) {
    case 'PLANNED': return { action: 'start', icon: 'i-lucide-play' }
    case 'RUNNING': return { action: 'end', icon: 'i-lucide-square' }
    default: return null
  }
})

const load = async () => {
  const { data, error } = await useAPI<EventDetail>(path, { method: 'GET' })
  if (error.value || !data.value) {
    const gone = error.value?.statusCode === 404
    // what is shown stays while the network is away for a moment, with everything typed in
    if (gone) event.value = null
    if (gone || !event.value) errorMessage.value = t(gone ? 'events.notFound' : 'events.loadError')
    return
  }
  errorMessage.value = null
  event.value = data.value
}

const saved = (changed: EventDetail) => {
  event.value = changed
  toast.add({ title: t('events.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const takeStep = async () => {
  const action = step.value!.action
  stepping.value = true
  // afterwards nothing can be changed any more, so nothing typed in may get lost
  if (action === 'end' && !await minutes.value?.saveIfDirty()) {
    stepping.value = false
    return
  }
  const { data, error } = await useAPI<EventDetail>(`${path}/${action}`, { method: 'POST' })
  stepping.value = false
  stepOpen.value = false
  if (error.value || !data.value) {
    const conflict = error.value?.statusCode === 409
    toast.add({ title: t(conflict ? 'events.conflictReloaded' : 'events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    if (conflict) await Promise.all([load(), loadPolls()])
    return
  }
  event.value = data.value
  // ending closes the open ones
  if (action === 'end') loadPolls()
  toast.add({ title: t(`events.steps.${action}.done`), icon: 'i-lucide-circle-check', color: 'primary' })
}

const remove = async () => {
  deleting.value = true
  const { error } = await useAPI(path, { method: 'DELETE' })
  deleting.value = false
  if (error.value) {
    toast.add({ title: t('events.deleteError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('events.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await navigateTo('/events')
}

// many may join within a moment: one request at a time is enough
let pending: ReturnType<typeof setTimeout> | undefined
let eventToo = false
let attendanceToo = false
// the polls tell how many may vote, which changes with the attendance
const refresh = (details: boolean, attendees = true) => {
  eventToo ||= details
  attendanceToo ||= attendees
  pending ??= setTimeout(() => {
    pending = undefined
    if (event.value?.activity) {
      eventToo = attendanceToo = false
      load()
      return
    }
    loadPolls()
    if (attendanceToo) attendance.value?.load()
    if (eventToo) load()
    eventToo = attendanceToo = false
  }, 500)
}
const { delayed, open } = useLiveChannel(`${path}/stream`, { refresh: () => refresh(true), onSignal: (name) => { if (name !== 'tasks') refresh(name === 'event', name !== 'voted') } })
onBeforeUnmount(() => clearTimeout(pending))

onMounted(async () => {
  await load()
  if (event.value?.management) await loadPolls()
  if (event.value && (event.value.status !== 'ENDED' || event.value.activity)) open()
})
</script>
