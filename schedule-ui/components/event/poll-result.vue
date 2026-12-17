<template>
  <div data-poll-result>
    <p class="text-sm text-muted" data-turnout>
      {{ $t('events.polls.result.turnout', { ballots: result.ballots, entitled: result.entitled }) }}
      <span v-if="result.externalBallots">{{ $t('events.polls.result.external', { count: result.externalBallots }) }}</span>
    </p>
    <ul class="mt-3 space-y-3">
      <li v-for="{ option, votes, externalVotes } in rows" :key="option.id" :data-result="option.id">
        <div class="flex items-baseline justify-between gap-3 text-sm">
          <span class="font-medium text-highlighted wrap-anywhere">{{ optionLabel(option) }}</span>
          <span class="shrink-0 text-right tabular-nums text-default">
            {{ $t('events.polls.result.votes', votes) }}<template v-if="option.kind !== 'ABSTAIN'"> · {{ formatShare(votes, result.percentBase) }}</template>
            <span v-if="externalVotes" class="block text-xs text-muted">{{ $t('events.polls.result.external', { count: externalVotes }) }}</span>
          </span>
        </div>
        <div v-if="option.kind !== 'ABSTAIN'" class="mt-1 h-2 overflow-hidden rounded-full bg-accented" aria-hidden="true">
          <div class="h-full rounded-full bg-primary" :style="{ width: `${result.percentBase ? votes / result.percentBase * 100 : 0}%` }" />
        </div>
      </li>
    </ul>
    <p v-if="hasAbstention || poll.maxChoices > 1" class="mt-3 text-xs text-muted">{{ $t(poll.maxChoices > 1 ? 'events.polls.result.baseSeveral' : 'events.polls.result.base') }}</p>
    <p v-if="result.correctedAt" class="mt-1 text-xs text-muted" data-corrected>{{ $t('events.polls.result.corrected', { time: formatInstant(result.correctedAt) }) }}</p>
    <p v-if="poll.type === 'ANONYMOUS' && result.ballots < ANONYMITY_MIN_BALLOTS" class="mt-3 flex items-start gap-1.5 text-sm text-warning" data-few-ballots>
      <UIcon name="i-lucide-triangle-alert" class="mt-0.5 size-4 shrink-0" />{{ $t('events.polls.result.fewBallots') }}
    </p>

    <template v-if="poll.type === 'PUBLIC'">
      <UButton
        class="mt-3" size="sm" color="neutral" variant="outline" :icon="names ? 'i-lucide-chevron-up' : 'i-lucide-users'" :label="$t(names ? 'events.polls.names.hide' : 'events.polls.names.show')"
        :loading="loading" :aria-expanded="!!names" data-show-names @click="toggleNames"
      />
      <p v-if="failed" class="mt-2 text-sm text-error" role="alert">{{ $t('events.polls.names.error') }}</p>
      <p v-else-if="names && !names.length" class="mt-2 text-sm text-muted">{{ $t('events.polls.names.empty') }}</p>
      <ul v-else-if="names" class="mt-2 divide-y divide-default text-sm" data-names>
        <li v-for="vote in names" :key="`${vote.name}|${vote.youth}`" class="flex flex-wrap justify-between gap-x-3 py-2">
          <span class="text-highlighted wrap-anywhere">{{ vote.youth ? $t('events.polls.names.youth', { name: vote.name }) : vote.name }}</span>
          <span class="text-muted wrap-anywhere">{{ optionLabels(poll, vote.optionIds) }}</span>
        </li>
      </ul>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { NamedVote, Poll } from '~/types/poll'

/** The result of a closed poll; who voted what in a public one only on request. */
const props = defineProps<{ eventId: string, poll: Poll }>()

const { formatInstant } = useEvents()
const { optionLabel, optionLabels, formatShare } = usePollTexts()

const result = computed(() => props.poll.result!)
const rows = computed(() => props.poll.options.map(option => ({ option, votes: 0, externalVotes: null as number | null, ...result.value.options.find(entry => entry.optionId === option.id) })))
const hasAbstention = computed(() => props.poll.options.some(option => option.kind === 'ABSTAIN'))

const names = ref<NamedVote[] | null>(null)
const loading = ref(false)
const failed = ref(false)
const toggleNames = async () => {
  failed.value = false
  if (names.value) {
    names.value = null
    return
  }
  loading.value = true
  const { data, error } = await useAPI<NamedVote[]>(`/events/${props.eventId}/polls/${props.poll.id}/votes`, { method: 'GET' })
  loading.value = false
  if (error.value || !data.value) failed.value = true
  else names.value = data.value
}
</script>
