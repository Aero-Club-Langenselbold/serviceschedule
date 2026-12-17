<template>
  <section v-if="attendance && (started || attendance.youthVote)" class="rounded-xl border border-default bg-default p-4" data-event-attendance>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t(started ? 'events.attendance.title' : 'events.attendance.youthTitle') }}</h2>
      <HelpButton topic="events/manage#attendance" />
    </div>

    <template v-if="started">
      <dl class="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-3" aria-live="polite">
        <div data-present>
          <dt class="text-sm text-muted">{{ $t('events.attendance.present') }}</dt>
          <dd class="text-2xl font-semibold text-highlighted">{{ attendance.present }}</dd>
        </div>
        <div data-present-votes>
          <dt class="text-sm text-muted">{{ $t('events.attendance.votes') }}</dt>
          <dd class="text-2xl font-semibold text-highlighted">{{ $t('events.attendance.votesOf', { present: attendance.presentVotes, all: attendance.votes }) }}</dd>
        </div>
        <div v-if="attendance.quorum !== null" data-quorum>
          <dt class="text-sm text-muted">{{ $t('events.form.quorum') }}</dt>
          <dd class="mt-1">
            <UBadge :color="hasQuorum ? 'success' : 'warning'" variant="subtle" :icon="hasQuorum ? 'i-lucide-check' : 'i-lucide-triangle-alert'">
              {{ $t(hasQuorum ? 'events.attendance.quorumReached' : 'events.attendance.quorumMissing', { quorum: attendance.quorum }) }}
            </UBadge>
          </dd>
        </div>
      </dl>
    </template>

    <div v-if="attendance.youthVote" class="mt-4 flex flex-col gap-3 rounded-lg border border-default p-3 sm:flex-row sm:items-center sm:justify-between" data-youth>
      <div class="text-sm">
        <p class="text-muted">{{ $t('events.attendance.youth') }}</p>
        <p class="font-medium text-highlighted">{{ attendance.youthRepresentative?.name ?? $t('events.attendance.youthNobody') }}</p>
        <p v-if="youthWarning" class="mt-1 flex items-center gap-1.5 text-warning" data-youth-warning>
          <UIcon name="i-lucide-triangle-alert" class="size-4 shrink-0" />{{ youthWarning }}
        </p>
      </div>
      <div v-if="!ended" class="flex flex-wrap gap-2">
        <UButton v-if="attendance.youthRepresentative" size="sm" color="neutral" variant="ghost" :label="$t('events.attendance.youthRemove')" :disabled="!!busy || pollOpen" data-remove-youth @click="represent(null)" />
        <UButton size="sm" color="neutral" variant="outline" :label="$t(attendance.youthRepresentative ? 'events.attendance.youthChange' : 'events.attendance.youthChoose')" :disabled="pollOpen" data-choose-youth @click="youthOpen = true" />
      </div>
    </div>

    <div v-if="running" class="mt-5">
      <h3 class="font-medium text-highlighted">{{ $t('events.attendance.enterTitle') }}</h3>
      <p class="mt-1 mb-3 text-sm text-muted">{{ $t('events.attendance.enterHint') }}</p>
      <EventMemberSearch ref="entry" :event-id="event.id" entering :busy="busy" @choose="enter" />
    </div>

    <template v-if="started">
      <div class="mt-5 flex flex-wrap items-center justify-between gap-2">
        <h3 class="font-medium text-highlighted">{{ $t('events.attendance.list') }}</h3>
        <UButton
          v-if="running && attendance.attendees.length" size="sm" color="neutral" variant="outline" icon="i-lucide-refresh-cw" :label="$t('events.attendance.recheck')" :loading="busy === RECHECK"
          :disabled="!!busy || pollOpen" data-recheck @click="recheck"
        />
      </div>
      <p v-if="running && pollOpen" class="mt-1 text-sm text-muted" data-poll-open-hint>{{ $t('events.attendance.pollOpen') }}</p>
      <p v-if="!attendance.attendees.length" class="mt-2 text-sm text-muted" data-no-attendees>{{ $t('events.attendance.empty') }}</p>
      <ul v-else class="mt-2 divide-y divide-default">
        <li v-for="attendee in sorted" :key="attendee.id" class="flex flex-col gap-2 py-3 sm:flex-row sm:items-center sm:justify-between" :data-attendee="attendee.id">
          <div class="min-w-0 text-sm" :class="{ 'opacity-60': attendee.leftAt }">
            <p class="flex flex-wrap items-center gap-2">
              <span class="font-medium text-highlighted wrap-anywhere">{{ attendee.name }}</span>
              <UBadge v-if="attendee.representsYouth" color="info" variant="subtle" size="sm">{{ $t('events.attendance.representsYouth') }}</UBadge>
            </p>
            <p class="text-muted">
              {{ attendee.selfJoined ? $t('events.attendance.selfJoined', { time: formatInstant(attendee.joinedAt, true) })
                : $t('events.attendance.entered', { time: formatInstant(attendee.joinedAt, true), name: attendee.addedBy ?? $t('common.unknownUser') }) }}
              <template v-if="attendee.leftAt"> · {{ $t('events.attendance.leftAt', { time: formatInstant(attendee.leftAt, true) }) }}</template>
            </p>
          </div>
          <div class="flex flex-wrap items-center gap-2 sm:justify-end">
            <UBadge :color="attendee.votingReason === 'ELIGIBLE' ? 'success' : 'neutral'" variant="subtle" data-reason>{{ reasonLabel(attendee) }}</UBadge>
            <UButton
              v-if="running && attendee.removable" size="sm" color="error" variant="ghost" icon="i-lucide-trash-2" :aria-label="`${$t('events.attendance.remove')}: ${attendee.name}`" :title="$t('events.attendance.remove')"
              :disabled="!!busy" data-remove-attendee @click="askRemove(attendee)"
            />
            <UButton
              v-if="running" size="sm" color="neutral" variant="outline" :label="$t(attendee.leftAt ? 'events.attendance.back' : 'events.attendance.left')" :loading="busy === attendee.id"
              :disabled="!!busy" :aria-label="`${$t(attendee.leftAt ? 'events.attendance.back' : 'events.attendance.left')}: ${attendee.name}`" data-left @click="setLeft(attendee)"
            />
          </div>
        </li>
      </ul>
    </template>

    <UModal v-model:open="youthOpen" :title="$t('events.attendance.youthChoose')" :description="$t('events.attendance.youthHint')">
      <template #body>
        <EventMemberSearch :event-id="event.id" :busy="busy" @choose="represent($event.id)" />
      </template>
    </UModal>

    <UModal v-model:open="removeOpen" :title="$t('events.attendance.removeTitle', { name: removing?.name })">
      <template #body>
        <p class="text-sm text-default">{{ $t('events.attendance.removeText') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="removeOpen = false" />
          <UButton color="error" :label="$t('events.attendance.remove')" :loading="!!busy" data-confirm-remove @click="remove" />
        </div>
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { Attendance, Attendee, EventCandidate, EventDetail } from '~/types/event'

/** Who is there, for event administrators: the numbers for the quorum, entering members without a device, leaving, the youth. `pollOpen`: the votes there are must not change meanwhile. */
const props = defineProps<{ event: EventDetail, pollOpen?: boolean }>()

const { t } = useI18n()
const toast = useToast()
const { formatInstant, reasonLabel } = useEvents()

const RECHECK = 'recheck'
const path = `/events/${props.event.id}`
const attendance = ref<Attendance | null>(null)
// the member, attendee or action being saved; one at a time
const busy = ref<string | null>(null)
const youthOpen = ref(false)
const entry = ref<{ clear: () => void } | null>(null)

const running = computed(() => props.event.status === 'RUNNING')
const ended = computed(() => props.event.status === 'ENDED')
const started = computed(() => running.value || ended.value)
const hasQuorum = computed(() => attendance.value!.presentVotes >= attendance.value!.quorum!)
// who left goes to the end, both by name
const sorted = computed(() => [...attendance.value!.attendees].sort((a, b) => Number(!!a.leftAt) - Number(!!b.leftAt)))
const youthWarning = computed(() => {
  const representative = attendance.value!.youthRepresentative
  if (ended.value) return null
  if (!representative) return t('events.attendance.youthMissing')
  return running.value && !representative.present ? t('events.attendance.youthAbsent') : null
})

const load = async () => {
  const { data, error } = await useAPI<Attendance>(`${path}/attendees`, { method: 'GET' })
  // while something is saved its answer is newer
  if (!error.value && data.value && !busy.value) attendance.value = data.value
}
defineExpose({ load, quorumMissing: computed(() => !!attendance.value && attendance.value.quorum !== null && !hasQuorum.value) })

const save = async (what: string, url: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => {
  busy.value = what
  const { data, error } = await useAPI<Attendance>(`${path}/${url}`, { method, body })
  busy.value = null
  if (error.value || !data.value) {
    toast.add({ title: t(error.value?.statusCode === 409 ? 'events.attendance.refused' : 'events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    // what is shown is out of date
    if (error.value?.statusCode === 409) load()
    return false
  }
  attendance.value = data.value
  return true
}

const enter = async (member: EventCandidate) => {
  if (await save(member.id, 'attendees', 'POST', { participantId: member.id })) {
    toast.add({ title: t('events.attendance.enteredDone', { name: member.name }), icon: 'i-lucide-circle-check', color: 'primary' })
    entry.value?.clear()
  }
}
const setLeft = (attendee: Attendee) => save(attendee.id, `attendees/${attendee.id}/left`, 'PUT', { left: !attendee.leftAt })
const removing = ref<Attendee | null>(null)
const removeOpen = ref(false)
const askRemove = (attendee: Attendee) => {
  removing.value = attendee
  removeOpen.value = true
}
const remove = async () => {
  await save(removing.value!.id, `attendees/${removing.value!.id}`, 'DELETE')
  removeOpen.value = false
}
const recheck = async () => {
  if (await save(RECHECK, 'attendees/recheck', 'POST')) toast.add({ title: t('events.attendance.rechecked'), icon: 'i-lucide-circle-check', color: 'primary' })
}
const represent = async (participantId: string | null) => {
  if (await save(participantId ?? 'nobody', 'youth-representative', 'PUT', { participantId })) youthOpen.value = false
}

onMounted(load)
</script>
