<template>
  <div data-ballot>
    <h4 v-if="heading" class="mb-2 font-medium text-highlighted">{{ heading }}</h4>
    <p v-if="vote.blocked" class="flex items-start gap-1.5 text-sm text-muted" data-blocked>
      <UIcon name="i-lucide-info" class="mt-0.5 size-4 shrink-0" />{{ $t(`events.polls.blocked.${vote.blocked}`) }}
    </p>
    <p v-else-if="anonymous && vote.voted" class="flex items-center gap-2 font-medium text-success" role="status" data-voted>
      <UIcon name="i-lucide-circle-check" class="size-5 shrink-0" />{{ $t('events.polls.vote.done') }}
    </p>
    <template v-else>
      <div v-if="poll.maxChoices === 1" class="grid gap-3" :class="{ 'sm:grid-cols-3': poll.answerType === 'YES_NO' }" role="group" :aria-label="heading ?? poll.question">
        <UButton
          v-for="option in poll.options" :key="option.id" size="xl" block :icon="ICONS[option.kind]" :color="isSaved(option.id) ? 'primary' : 'neutral'" :variant="isSaved(option.id) ? 'solid' : 'outline'"
          class="min-h-12 justify-center wrap-anywhere" :aria-pressed="isSaved(option.id)" :loading="busy && chosen.includes(option.id)" :disabled="busy || disabled" :label="optionLabel(option)"
          :data-option="option.id" @click="choose([option.id])"
        />
      </div>
      <form v-else class="space-y-3" @submit.prevent="choose(chosen)">
        <fieldset class="space-y-3" :disabled="busy || disabled">
          <legend class="mb-3 text-sm text-muted">{{ $t('events.polls.vote.several', { max: poll.maxChoices }) }}</legend>
          <UCheckbox
            v-for="option in poll.options" :key="option.id" :model-value="chosen.includes(option.id)" :label="optionLabel(option)" :disabled="busy || disabled || isFull(option)"
            :data-option="option.id" @update:model-value="toggle(option, !!$event)"
          />
        </fieldset>
        <UButton type="submit" icon="i-lucide-vote" :label="$t(vote.voted ? 'events.polls.vote.change' : 'events.polls.vote.submit')" :loading="busy" :disabled="disabled || !chosen.length || unchanged" data-cast />
      </form>
      <p v-if="vote.voted" class="mt-3 flex items-start gap-1.5 text-sm text-muted" role="status" data-voted>
        <UIcon name="i-lucide-circle-check" class="mt-0.5 size-4 shrink-0 text-success" />{{ $t('events.polls.vote.saved', { answer: optionLabels(poll, vote.optionIds) }) }}
      </p>
    </template>

    <UModal v-model:open="confirmOpen" :title="$t('events.polls.vote.confirmTitle')">
      <template #body>
        <p class="text-sm text-muted">{{ heading ?? $t('events.polls.vote.yours') }}</p>
        <p class="mt-1 text-lg font-semibold text-highlighted wrap-anywhere" data-chosen>{{ optionLabels(poll, chosen) }}</p>
        <p class="mt-3 text-sm text-default">{{ $t('events.polls.vote.confirmText') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="confirmOpen = false" />
          <UButton icon="i-lucide-vote" :label="$t('events.polls.vote.submit')" :loading="busy" :disabled="disabled" data-confirm-vote @click="cast" />
        </div>
      </template>
    </UModal>
  </div>
</template>

<script lang="ts" setup>
import type { OwnVote, Poll, PollOption } from '~/types/poll'

/** One vote in an open poll, the own one or the one of the youth. A public one can be changed until the poll closes, an anonymous one is asked for first as it cannot. */
const props = defineProps<{ poll: Poll, vote: OwnVote, heading?: string, disabled?: boolean, send: (optionIds: string[]) => Promise<boolean> }>()

const { optionLabel, optionLabels } = usePollTexts()
const ICONS = { YES: 'i-lucide-check', NO: 'i-lucide-x', ABSTAIN: 'i-lucide-minus', CUSTOM: undefined }

const chosen = ref<string[]>([...props.vote.optionIds])
const busy = ref(false)
const confirmOpen = ref(false)

const anonymous = computed(() => props.poll.type === 'ANONYMOUS')
const isSaved = (id: string) => props.vote.optionIds.includes(id)
const unchanged = computed(() => props.vote.voted && chosen.value.length === props.vote.optionIds.length && chosen.value.every(isSaved))
// saved on another device, or meanwhile; loading the same again keeps what is being chosen
watch(() => props.vote.optionIds.join(), () => { if (!busy.value) chosen.value = [...props.vote.optionIds] })

const isAbstention = (id: string) => props.poll.options.find(option => option.id === id)?.kind === 'ABSTAIN'
const isFull = (option: PollOption) => option.kind !== 'ABSTAIN' && !chosen.value.includes(option.id) && chosen.value.filter(id => !isAbstention(id)).length >= props.poll.maxChoices
/** Abstaining goes with nothing else. */
const toggle = (option: PollOption, on: boolean) => {
  const others = chosen.value.filter(id => id !== option.id)
  chosen.value = !on ? others : option.kind === 'ABSTAIN' ? [option.id] : [...others.filter(id => !isAbstention(id)), option.id]
}

const cast = async () => {
  if (busy.value) return
  busy.value = true
  const done = await props.send(chosen.value)
  busy.value = false
  confirmOpen.value = false
  if (!done && props.poll.maxChoices === 1) chosen.value = [...props.vote.optionIds]
}
const choose = (optionIds: string[]) => {
  chosen.value = optionIds
  if (anonymous.value) confirmOpen.value = true
  else cast()
}
</script>
