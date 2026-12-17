<template>
  <UModal v-model:open="open" :title="$t('events.polls.external.title')" :description="poll.question">
    <template #actions>
      <HelpButton topic="events/manage#poll-external" dialog />
    </template>
    <template #body>
      <form class="space-y-4" novalidate @submit.prevent="save">
        <p class="text-sm text-muted">{{ $t('events.polls.external.hint', limit) }}</p>
        <UAlert v-if="failed" :description="$t('events.saveError')" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" />
        <UFormField v-if="several" :label="$t('events.polls.external.ballots')" :help="$t('events.polls.external.ballotsHint')">
          <UInput v-model="ballots" type="number" min="0" :max="limit" class="w-28" data-external-ballots />
        </UFormField>
        <UFormField v-for="(option, index) in poll.options" :key="option.id" :label="optionLabel(option)" :ui="{ label: 'wrap-anywhere' }">
          <UInput v-model="votes[index]" type="number" min="0" :max="limit" class="w-28" :data-external-option="option.id" />
        </UFormField>
        <p class="text-sm" :class="problem ? 'text-error' : 'text-default'" aria-live="polite" data-external-sum>{{ problem ?? $t('events.polls.external.sum', { ballots: cast, limit }) }}</p>
        <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
          <UButton type="submit" :label="$t('events.polls.external.save')" :loading="saving" :disabled="!!problem" data-save-external />
        </div>
      </form>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Poll, PollChange } from '~/types/poll'

/** The votes by show of hands or on paper of a closed poll; with them its result is known. Nothing typed in counts as 0. */
const props = defineProps<{ poll: Poll, change: PollChange }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const { optionLabel } = usePollTexts()

const votes = ref<(number | string)[]>([])
const ballots = ref<number | string>('')
const saving = ref(false)
const failed = ref(false)
watch(open, (isOpen) => {
  if (!isOpen) return
  failed.value = false
  // known again only for public polls
  votes.value = props.poll.options.map(option => props.poll.result?.options.find(entry => entry.optionId === option.id)?.externalVotes ?? '')
  ballots.value = props.poll.result?.externalBallots ?? ''
}, { immediate: true })

const limit = computed(() => props.poll.management!.external!)
const several = computed(() => props.poll.maxChoices > 1)
const counts = computed(() => votes.value.map(Number))
// with one answer per ballot there are as many ballots as votes
const cast = computed(() => several.value ? Number(ballots.value) : counts.value.reduce((sum, count) => sum + count, 0))
const problem = computed(() => {
  if ([...counts.value, cast.value].some(count => !Number.isInteger(count) || count < 0)) return t('events.polls.external.invalid')
  if (cast.value > limit.value) return t('events.polls.external.tooMany', limit.value)
  return isPossibleCount(props.poll, cast.value, counts.value) ? null : t('events.polls.external.impossible', { max: props.poll.maxChoices })
})

const save = async () => {
  if (problem.value || saving.value) return
  saving.value = true
  const body = { ballots: cast.value, counts: props.poll.options.map((option, index) => ({ optionId: option.id, votes: counts.value[index]! })) }
  failed.value = await props.change(`/${props.poll.id}/external-votes`, 'PUT', body) !== null
  saving.value = false
  if (!failed.value) open.value = false
}
</script>
