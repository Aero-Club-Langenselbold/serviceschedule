<template>
  <section v-if="shown.length || participant" class="rounded-xl border border-default bg-default p-4" data-event-polls>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.polls.title') }}</h2>
      <HelpButton topic="events/overview#vote" />
    </div>
    <!-- opening one is read out, the page brings it without any action -->
    <p class="sr-only" aria-live="polite">{{ announcement }}</p>
    <p v-if="!shown.length" class="mt-1 text-sm text-muted" data-no-polls>{{ $t('events.polls.none') }}</p>
    <ul v-else class="mt-4 space-y-4">
      <li v-for="poll in shown" :key="poll.id" class="rounded-lg border p-4" :class="poll.status === 'OPEN' ? 'border-primary' : 'border-default'" :data-poll="poll.id">
        <EventPollHead :poll="poll" :motions="motions" />
        <template v-if="poll.status === 'OPEN'">
          <EventPollCountdown v-if="poll.closesAt" :key="poll.closesAt" class="mt-3" :closes-at="poll.closesAt" :offset="offset" @over="over = poll.closesAt" />
          <p v-if="!ownSession" class="mt-4 text-sm text-muted" data-not-own>{{ $t('events.polls.blocked.SESSION') }}</p>
          <div v-else-if="poll.own" class="mt-4 space-y-5">
            <p v-if="poll.type === 'ANONYMOUS' && votes(poll).some(({ vote }) => !vote.blocked && !vote.voted)" class="flex items-start gap-1.5 text-sm text-muted" data-anonymous-hint>
              <UIcon name="i-lucide-lock" class="mt-0.5 size-4 shrink-0" />{{ $t('events.polls.vote.anonymousHint') }}
            </p>
            <EventBallot
              v-for="{ youth, vote } in votes(poll)" :key="String(youth)" :poll="poll" :vote="vote" :heading="poll.youth ? $t(youth ? 'events.polls.vote.youth' : 'events.polls.vote.yours') : undefined"
              :disabled="!!poll.closesAt && over === poll.closesAt" :send="optionIds => send(poll, optionIds, youth)" :data-youth-ballot="youth || undefined"
            />
          </div>
        </template>
        <template v-else>
          <p v-for="{ youth, vote } in votes(poll).filter(({ vote }) => vote.voted)" :key="String(youth)" class="mt-2 text-sm text-default" data-own-vote>
            {{ $t(youth ? 'events.polls.vote.youth' : 'events.polls.vote.yours') }}: {{ vote.optionIds.length ? optionLabels(poll, vote.optionIds) : $t('events.polls.vote.cast') }}
          </p>
          <EventPollResult v-if="poll.result" class="mt-3" :event-id="eventId" :poll="poll" />
          <p v-else class="mt-3 text-sm text-muted" data-result-pending>{{ $t('events.polls.result.pending') }}</p>
        </template>
      </li>
    </ul>
  </section>
</template>

<script lang="ts" setup>
import type { Motion, OwnVote, Poll, PollChange } from '~/types/poll'

/** The polls for participants: voting while they are open, then the results. `ownSession`: nobody votes for somebody else. */
const props = defineProps<{ eventId: string, polls: Poll[], motions: Motion[], offset: number, change: PollChange, participant: boolean, ownSession: boolean }>()

const { t } = useI18n()
const toast = useToast()
const { optionLabels } = usePollTexts()

const shown = computed(() => pollsForParticipants(props.polls))
// the end of the time limit that is over; extending the poll opens it again
const over = ref<string | null>(null)

/** Who has no vote but casts the one of the youth only needs the latter. */
const votes = (poll: Poll): { youth: boolean, vote: OwnVote }[] => [
  ...(poll.own && !(poll.youth && poll.own.blocked === 'NO_VOTE') ? [{ youth: false, vote: poll.own }] : []),
  ...(poll.youth ? [{ youth: true, vote: poll.youth }] : [])
]

const announcement = ref('')
watch(() => shown.value.filter(poll => poll.status === 'OPEN'), (open, former) => {
  const added = open.find(poll => !former.some(({ id }) => id === poll.id))
  if (added) announcement.value = t('events.polls.opened', { question: added.question })
})

const send = async (poll: Poll, optionIds: string[], youth: boolean) => {
  const refused = await props.change(`/${poll.id}/vote`, 'PUT', { optionIds, youth })
  if (refused === null) return true
  // the answer may have got lost after the vote was saved: an anonymous vote is never sent twice then
  const now = props.polls.find(({ id }) => id === poll.id)?.[youth ? 'youth' : 'own']
  if (poll.type === 'ANONYMOUS' && now?.voted) return true
  toast.add({ title: t(refused === 409 ? 'events.polls.vote.closed' : refused === 403 ? 'events.polls.blocked.NO_VOTE' : 'events.polls.vote.error'), icon: 'i-lucide-bomb', color: 'error' })
  return false
}
</script>
