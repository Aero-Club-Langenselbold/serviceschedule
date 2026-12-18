<template>
  <section class="rounded-xl border border-default bg-default p-4" data-poll-manager>
    <div class="flex flex-wrap items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.polls.title') }}</h2>
      <HelpButton topic="events/manage#polls" />
      <UButton v-if="!ended" class="ml-auto" size="sm" icon="i-lucide-plus" :label="$t('events.polls.add')" data-add-poll @click="edit(null)" />
    </div>
    <p v-if="!polls.length" class="mt-1 text-sm text-muted" data-no-polls>{{ $t(ended ? 'events.polls.noneEnded' : 'events.polls.noneYet') }}</p>
    <ul v-else class="mt-4 space-y-4">
      <li v-for="poll in polls" :key="poll.id" class="rounded-lg border p-4" :class="poll.status === 'OPEN' ? 'border-primary' : 'border-default'" :data-poll="poll.id">
        <EventPollHead :poll="poll" :motions="motions" />
        <p v-if="poll.answerType === 'CUSTOM' && !poll.result" class="mt-2 text-sm text-default wrap-anywhere" data-answers>{{ poll.options.map(optionLabel).join(' · ') }}</p>
        <ul class="mt-2 space-y-1 text-sm text-muted">
          <li v-if="poll.maxChoices > 1">{{ $t('events.polls.vote.several', { max: poll.maxChoices }) }}</li>
          <li v-if="poll.status === 'DRAFT'">{{ poll.durationSeconds ? $t('events.polls.limit', { duration: formatDuration(poll.durationSeconds) }) : $t('events.polls.noLimit') }}</li>
          <li v-if="poll.management!.exclusions.length" data-excluded>{{ $t('events.polls.exclusions.count', poll.management!.exclusions.length) }}</li>
          <li v-if="poll.management!.quorumNeeded !== null" :class="{ 'text-warning': poll.management!.quorumVotes! < poll.management!.quorumNeeded! }" data-poll-quorum>
            {{ $t(poll.management!.quorumVotes! < poll.management!.quorumNeeded! ? 'events.polls.quorumMissing' : 'events.polls.quorum', { present: poll.management!.quorumVotes, needed: poll.management!.quorumNeeded }) }}
          </li>
        </ul>

        <template v-if="poll.status === 'DRAFT' && !ended">
          <div class="mt-4 flex flex-wrap gap-2">
            <UButton size="sm" icon="i-lucide-play" :label="$t('events.polls.open.button')" :disabled="busy || !running" data-open-poll @click="ask('open', poll)" />
            <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('common.edit')" :disabled="busy" data-edit-poll @click="edit(poll)" />
            <UButton v-if="running" size="sm" color="neutral" variant="outline" icon="i-lucide-user-x" :label="$t('events.polls.exclusions.button')" :disabled="busy" data-exclusions @click="exclude(poll)" />
            <UButton size="sm" color="error" variant="outline" icon="i-lucide-trash-2" :label="$t('common.delete')" :disabled="busy" data-delete-poll @click="ask('delete', poll)" />
            <div v-if="drafts.length > 1" class="flex">
              <UButton
                v-for="step in ([-1, 1] as const)" :key="step" size="sm" color="neutral" variant="ghost" :icon="step < 0 ? 'i-lucide-arrow-up' : 'i-lucide-arrow-down'" :disabled="busy || !drafts[drafts.indexOf(poll) + step]"
                :aria-label="$t(step < 0 ? 'events.polls.moveUp' : 'events.polls.moveDown', { question: poll.question })" :data-move="step" @click="move(poll, step)"
              />
            </div>
          </div>
          <p v-if="!running" class="mt-2 text-sm text-muted">{{ $t('events.polls.open.notRunning') }}</p>
        </template>

        <template v-else-if="poll.status === 'OPEN'">
          <EventPollCountdown v-if="poll.closesAt" :key="poll.closesAt" class="mt-3" :closes-at="poll.closesAt" :offset="offset" />
          <div class="mt-3 text-sm">
            <p class="font-medium text-highlighted" data-voted-count>{{ $t('events.polls.votedOf', { voted: poll.management!.voted, entitled: poll.management!.entitled }) }}</p>
            <UProgress class="mt-2" :model-value="poll.management!.voted!" :max="Math.max(poll.management!.entitled!, poll.management!.voted!, 1)" :aria-label="$t('events.polls.progress')" />
            <p v-if="poll.management!.external" class="mt-2 text-default" data-external-voters>{{ $t('events.polls.external.voters', poll.management!.external) }}</p>
            <p class="mt-2 text-muted">{{ $t('events.polls.noInterim') }}</p>
          </div>
          <div class="mt-4 flex flex-wrap gap-2">
            <UButton size="sm" icon="i-lucide-square" :label="$t('events.polls.close.button')" :disabled="busy" data-close-poll @click="ask('close', poll)" />
            <UDropdownMenu v-if="poll.closesAt" :items="extensions(poll)">
              <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-clock-plus" :label="$t('events.polls.extend.button')" :disabled="busy" data-extend-poll />
            </UDropdownMenu>
          </div>
        </template>

        <template v-else-if="poll.status === 'CLOSED'">
          <EventPollResult v-if="poll.result" class="mt-3" :event-id="event.id" :poll="poll" />
          <UAlert v-else class="mt-3" color="warning" variant="subtle" icon="i-lucide-hand" :title="$t('events.polls.external.missing', poll.management!.external!)" :description="$t('events.polls.external.missingHint')" data-external-missing />
          <UButton
            v-if="running && poll.management!.external" class="mt-3" size="sm" :color="poll.result ? 'neutral' : 'primary'" :variant="poll.result ? 'outline' : 'solid'" icon="i-lucide-hand"
            :label="$t(poll.result ? 'events.polls.external.correct' : 'events.polls.external.enter')" data-enter-external @click="enterExternal(poll)"
          />
        </template>
      </li>
    </ul>

    <EventPollForm v-model:open="formOpen" :poll="chosen" :motions="motions" :change="change" />
    <EventPollExclusions v-if="chosen" v-model:open="exclusionsOpen" :event-id="event.id" :poll="chosen" :change="change" />
    <EventPollExternal v-if="chosen?.status === 'CLOSED'" v-model:open="externalOpen" :poll="chosen" :change="change" />

    <UModal v-if="question && chosen" v-model:open="questionOpen" :title="$t(`events.polls.${question}.title`)" :description="chosen.question">
      <template #body>
        <p class="text-sm text-default">{{ $t(`events.polls.${question}.text`) }}</p>
        <p v-if="question === 'open' && quorumMissing" class="mt-3 flex items-start gap-1.5 text-sm text-warning" data-open-without-quorum>
          <UIcon name="i-lucide-triangle-alert" class="mt-0.5 size-4 shrink-0" />{{ $t('events.polls.open.noQuorum') }}
        </p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="questionOpen = false" />
          <UButton :color="question === 'delete' ? 'error' : 'primary'" :label="$t(question === 'delete' ? 'common.delete' : `events.polls.${question}.button`)" :loading="busy" data-confirm-poll @click="confirm" />
        </div>
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'
import type { Motion, Poll, PollChange } from '~/types/poll'

/** The polls for event administrators: preparing, opening, closing, the votes outside of the application. */
const props = defineProps<{ event: EventDetail, polls: Poll[], motions: Motion[], offset: number, change: PollChange, quorumMissing?: boolean }>()

const { t } = useI18n()
const toast = useToast()
const { optionLabel, formatDuration } = usePollTexts()

const running = computed(() => props.event.status === 'RUNNING')
const ended = computed(() => props.event.status === 'ENDED')
const drafts = computed(() => props.polls.filter(poll => poll.status === 'DRAFT'))

const busy = ref(false)
const run = async (url: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => {
  busy.value = true
  const refused = await props.change(url, method, body)
  busy.value = false
  if (refused !== null) toast.add({ title: t(refused === 409 ? 'events.polls.conflict' : 'events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
  return refused === null
}

// the poll a dialog is about, followed live
const chosenId = ref<string | null>(null)
const chosen = computed(() => props.polls.find(poll => poll.id === chosenId.value) ?? null)
const formOpen = ref(false)
const exclusionsOpen = ref(false)
const externalOpen = ref(false)
const edit = (poll: Poll | null) => {
  chosenId.value = poll?.id ?? null
  formOpen.value = true
}
const exclude = (poll: Poll) => {
  chosenId.value = poll.id
  exclusionsOpen.value = true
}
const enterExternal = (poll: Poll) => {
  chosenId.value = poll.id
  externalOpen.value = true
}

const question = ref<'open' | 'close' | 'delete' | null>(null)
const questionOpen = ref(false)
const ask = (what: 'open' | 'close' | 'delete', poll: Poll) => {
  chosenId.value = poll.id
  question.value = what
  questionOpen.value = true
}
const confirm = async () => {
  const path = `/${chosenId.value}`
  await (question.value === 'delete' ? run(path, 'DELETE') : run(`${path}/${question.value}`, 'POST'))
  questionOpen.value = false
}

const EXTENSIONS = [60, 120, 300]
const extensions = (poll: Poll) => EXTENSIONS.map(seconds => ({ label: t('events.polls.extend.by', { duration: formatDuration(seconds) }), onSelect: () => { run(`/${poll.id}/extend`, 'POST', { seconds }) } }))
const move = (poll: Poll, step: -1 | 1) => {
  const pollIds = drafts.value.map(({ id }) => id)
  const index = pollIds.indexOf(poll.id)
  pollIds.splice(index + step, 0, ...pollIds.splice(index, 1))
  run('/order', 'PUT', { pollIds })
}
</script>
