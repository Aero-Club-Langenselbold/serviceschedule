<template>
  <UModal v-model:open="open" :title="$t(poll ? 'events.polls.form.edit' : 'events.polls.form.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="events/manage#poll-create" dialog />
    </template>
    <template #body>
      <form id="poll-form" class="space-y-5" novalidate @submit.prevent="save">
        <UAlert v-if="errorMessage" :description="errorMessage" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" data-poll-form-error />
        <UFormField v-if="motions.length" :label="$t('events.motions.poll.label')" :help="$t('events.motions.poll.hint')">
          <USelect v-model="form.motionId" :items="motionItems" class="w-full" data-poll-motion-select @update:model-value="motionChosen" />
        </UFormField>
        <UFormField :label="$t('events.polls.form.question')" :help="$t('events.polls.form.questionHint')" required>
          <UTextarea v-model="form.question" :rows="2" :maxlength="500" autoresize autofocus class="w-full" data-poll-question />
        </UFormField>
        <UFormField :label="$t('events.form.description')">
          <UTextarea v-model="form.description" :rows="2" :maxlength="2000" autoresize class="w-full" data-poll-description />
        </UFormField>
        <UFormField :label="$t('events.polls.form.type')">
          <URadioGroup v-model="form.type" :items="types" data-poll-type />
        </UFormField>
        <UFormField :label="$t('events.polls.form.answers')">
          <URadioGroup v-model="form.answerType" :items="answerTypes" data-poll-answer-type />
        </UFormField>
        <fieldset v-if="form.answerType === 'CUSTOM'" class="space-y-3 rounded-lg border border-default p-3" data-poll-answers>
          <legend class="sr-only">{{ $t('events.polls.form.answers') }}</legend>
          <div v-for="(_, index) in form.answers" :key="index" class="flex items-center gap-2">
            <UInput v-model="form.answers[index]" :maxlength="200" class="w-full" :placeholder="$t('events.polls.form.answer', { n: index + 1 })" :aria-label="$t('events.polls.form.answer', { n: index + 1 })" data-poll-answer />
            <UButton
              icon="i-lucide-x" color="neutral" variant="ghost" :disabled="form.answers.length <= 2" :aria-label="$t('events.polls.form.removeAnswer', { n: index + 1 })" data-remove-answer
              @click="form.answers.splice(index, 1)"
            />
          </div>
          <p v-if="duplicate" class="text-sm text-error" role="alert" data-duplicate-answers>{{ $t('events.polls.form.duplicate') }}</p>
          <UButton v-if="form.answers.length < MAX_ANSWERS" size="sm" color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('events.polls.form.addAnswer')" data-add-answer @click="form.answers.push('')" />
          <UFormField :label="$t('events.polls.form.maxChoices')" :help="$t('events.polls.form.maxChoicesHint')" :error="choicesInvalid ? $t('events.polls.form.maxChoicesInvalid', { max: form.answers.length }) : undefined">
            <UInput v-model="form.maxChoices" type="number" min="1" :max="form.answers.length" class="w-28" data-poll-max-choices />
          </UFormField>
          <USwitch v-model="form.abstention" :label="$t('events.polls.form.abstention')" data-poll-abstention />
        </fieldset>
        <div class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('events.polls.form.limit')" :help="$t('events.polls.form.limitHint')">
            <USelect v-model="form.limit" :items="limits" class="w-full" data-poll-limit />
          </UFormField>
          <UFormField v-if="form.limit === CUSTOM" :label="$t('events.polls.form.minutes')" :error="minutesInvalid && form.minutes !== '' ? $t('events.polls.form.minutesInvalid') : undefined" required>
            <UInput v-model="form.minutes" type="number" min="1" max="1440" class="w-full" data-poll-minutes />
          </UFormField>
        </div>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="poll-form" :label="$t('events.polls.form.save')" :loading="saving" :disabled="!valid" data-save-poll />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Motion, Poll, PollAnswerType, PollChange, PollInput, PollType } from '~/types/poll'

/** Creates a poll as a draft or changes a draft, also the motion it decides on. Members see it once it is opened. */
const props = defineProps<{ poll?: Poll | null, motions?: Motion[], change: PollChange }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const { formatDuration } = usePollTexts()
const { motionLabel } = useMotions()
const motions = computed(() => props.motions ?? [])

const MAX_ANSWERS = 20
const NONE = 'NONE'
const NO_MOTION = 'NO_MOTION'
const CUSTOM = 'CUSTOM'
const read = (poll?: Poll | null) => {
  const seconds = poll?.durationSeconds ?? null
  const answers = poll?.options.filter(option => option.kind === 'CUSTOM').map(option => option.label!) ?? []
  const listed = seconds === null || POLL_DURATIONS.includes(seconds)
  return {
    motionId: poll?.motionId ?? NO_MOTION, question: poll?.question ?? '', description: poll?.description ?? '', type: poll?.type ?? 'PUBLIC' as PollType, answerType: poll?.answerType ?? 'YES_NO' as PollAnswerType,
    answers: answers.length ? answers : ['', ''], abstention: poll?.options.some(option => option.kind === 'ABSTAIN') ?? true, maxChoices: (poll?.maxChoices ?? 1) as number | string,
    limit: seconds === null ? NONE : listed ? String(seconds) : CUSTOM, minutes: (listed ? '' : Math.ceil(seconds / 60)) as number | string
  }
}
const form = ref(read())
const saving = ref(false)
const errorMessage = ref<string | null>(null)
// the draft as it was when the form opened: changes of somebody else have to be a conflict
let base: Poll | null = null
watch(open, (isOpen) => {
  if (!isOpen) return
  errorMessage.value = null
  base = props.poll ?? null
  form.value = read(base)
}, { immediate: true })

const motionItems = computed(() => [
  { value: NO_MOTION, label: t('events.motions.poll.none') }, ...motions.value.map(motion => ({ value: motion.id, label: motionLabel(motions.value, motion.id)! }))
])
/** A question to start with, as long as none was typed in. */
const motionChosen = (id: string) => {
  const motion = motions.value.find(candidate => candidate.id === id)
  if (motion && !form.value.question.trim()) form.value.question = t('events.motions.poll.question', { title: motion.title })
}
const types = computed(() => (['PUBLIC', 'ANONYMOUS'] as const).map(value => ({ value, label: t(`events.polls.type.${value}`), description: t(`events.polls.form.typeHint.${value}`) })))
const answerTypes = computed(() => (['YES_NO', 'CUSTOM'] as const).map(value => ({ value, label: t(`events.polls.form.answerType.${value}`) })))
const limits = computed(() => [
  { value: NONE, label: t('events.polls.form.noLimit') }, ...POLL_DURATIONS.map(seconds => ({ value: String(seconds), label: formatDuration(seconds) })), { value: CUSTOM, label: t('events.polls.form.otherLimit') }
])

const isWhole = (value: number | string, max: number) => value !== '' && Number.isInteger(Number(value)) && Number(value) >= 1 && Number(value) <= max
const answers = computed(() => form.value.answers.map(answer => answer.trim()))
const duplicate = computed(() => {
  const given = answers.value.filter(Boolean).map(answer => answer.toLowerCase())
  return new Set(given).size < given.length
})
const choicesInvalid = computed(() => !isWhole(form.value.maxChoices, form.value.answers.length))
const minutesInvalid = computed(() => !isWhole(form.value.minutes, 1440))
const valid = computed(() => !!form.value.question.trim() && (form.value.limit !== CUSTOM || !minutesInvalid.value)
  && (form.value.answerType === 'YES_NO' || (answers.value.every(Boolean) && !duplicate.value && !choicesInvalid.value)))

const save = async () => {
  if (!valid.value || saving.value) return
  errorMessage.value = null
  const { motionId, question, description, type, answerType, abstention, maxChoices, limit, minutes } = form.value
  const custom = answerType === 'CUSTOM'
  const body: PollInput = {
    version: base?.management?.version ?? null, question: question.trim(), description: description.trim() || null,
    // a motion deleted meanwhile is no longer offered
    motionId: motionId !== NO_MOTION && motions.value.some(motion => motion.id === motionId) ? motionId : null, type, answerType, answers: custom ? answers.value : [],
    abstention: custom ? abstention : true, maxChoices: custom ? Number(maxChoices) : 1, durationSeconds: limit === NONE ? null : limit === CUSTOM ? Number(minutes) * 60 : Number(limit)
  }
  saving.value = true
  const refused = base ? await props.change(`/${base.id}`, 'PUT', body) : await props.change('', 'POST', body)
  saving.value = false
  // stays open with everything that was typed in
  if (refused === null) open.value = false
  else errorMessage.value = t(refused === 409 ? 'events.polls.conflict' : 'events.saveError')
}
</script>
