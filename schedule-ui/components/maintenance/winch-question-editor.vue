<template>
  <UModal v-model:open="open" :title="type ? $t('winch.questions.title', { type: type.name }) : ''" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="operations/winch-settings#questions" dialog />
    </template>
    <template #body>
      <form class="space-y-4" data-question-editor @submit.prevent="save">
        <p class="text-sm text-muted">{{ $t('winch.questions.hint') }}</p>

        <ol v-if="questions.length" class="space-y-3">
          <li v-for="(question, index) in questions" :key="question.key" class="space-y-3 rounded-lg border border-default p-3" data-question-row>
            <div class="flex items-start gap-2">
              <span class="mt-1.5 w-5 shrink-0 text-sm font-medium text-muted">{{ index + 1 }}.</span>
              <UInput
                v-model="question.question" class="flex-1" maxlength="300" :placeholder="$t('winch.questions.placeholder')"
                :aria-label="$t('winch.questions.question', { number: index + 1 })" data-question-text
              />
              <div class="flex shrink-0">
                <UButton
                  icon="i-lucide-chevron-up" color="neutral" variant="ghost" size="sm" :disabled="index === 0"
                  :aria-label="$t('winch.settings.moveUp')" @click="move(index, -1)"
                />
                <UButton
                  icon="i-lucide-chevron-down" color="neutral" variant="ghost" size="sm" :disabled="index === questions.length - 1"
                  :aria-label="$t('winch.settings.moveDown')" @click="move(index, 1)"
                />
                <UButton
                  icon="i-lucide-trash-2" color="error" variant="ghost" size="sm" :aria-label="$t('winch.questions.remove')"
                  data-remove-question @click="questions.splice(index, 1)"
                />
              </div>
            </div>
            <div class="flex flex-wrap items-center gap-3 pl-7">
              <USelect
                v-model="question.answerType" :items="answerTypeItems" class="w-48" :aria-label="$t('winch.questions.answerType')"
                data-answer-type
              />
              <USwitch v-model="question.required" :label="$t('winch.questions.requiredLabel')" data-question-required />
            </div>
            <UFormField
              v-if="question.answerType === 'CHOICE'" class="pl-7" :label="$t('winch.questions.options')" :help="$t('winch.questions.optionsHint')"
              :error="showErrors && options(question).length < 2 ? $t('winch.questions.optionsMissing') : undefined"
            >
              <UTextarea v-model="question.optionText" :rows="3" autoresize class="w-full" data-question-options />
            </UFormField>
          </li>
        </ol>
        <p v-else class="text-sm text-muted">{{ $t('winch.questions.none') }}</p>

        <UButton icon="i-lucide-plus" color="neutral" variant="outline" :label="$t('winch.questions.add')" data-add-question @click="add" />

        <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="open = false" />
          <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" data-save-questions />
        </div>
      </form>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { WinchAnswerType, WinchOption, WinchSettings } from '~/types/winch'

/**
 * The questions of an incident type: text, how they are answered (free text, yes/no, number, one of several options)
 * and whether an answer is required. Saved all at once; answers already given keep the question as it was asked.
 */
const props = defineProps<{ type: WinchOption | null }>()
const emit = defineEmits<{ close: [], update: [settings: WinchSettings] }>()

const ANSWER_TYPES: WinchAnswerType[] = ['YES_NO', 'TEXT', 'NUMBER', 'CHOICE']

type Row = { key: number, id: string | null, question: string, answerType: WinchAnswerType, optionText: string, required: boolean }

const { t } = useI18n()
const toast = useToast()

const questions = ref<Row[]>([])
const saving = ref(false)
const showErrors = ref(false)
let nextKey = 0

const open = computed({
  get: () => !!props.type,
  set: (isOpen: boolean) => {
    if (!isOpen) {
      emit('close')
    }
  }
})

const answerTypeItems = computed(() => ANSWER_TYPES.map(value => ({ label: t(`winch.questions.answerTypes.${value}`), value })))

watch(() => props.type, (type) => {
  showErrors.value = false
  questions.value = (type?.questions ?? []).map(question => ({
    key: nextKey++, id: question.id, question: question.question, answerType: question.answerType, optionText: question.options.join('\n'),
    required: question.required
  }))
}, { immediate: true })

const options = (row: Row) => [...new Set(row.optionText.split('\n').map(option => option.trim()).filter(Boolean))]

const add = () => questions.value.push({ key: nextKey++, id: null, question: '', answerType: 'YES_NO', optionText: '', required: true })

const move = (index: number, offset: number) => {
  const [moved] = questions.value.splice(index, 1)
  questions.value.splice(index + offset, 0, moved!)
}

const save = async () => {
  if (!props.type) {
    return
  }
  // empty rows are dropped, a choice needs two options
  const rows = questions.value.filter(row => row.question.trim())
  if (rows.some(row => row.answerType === 'CHOICE' && options(row).length < 2)) {
    showErrors.value = true
    return
  }
  saving.value = true
  const { data, error } = await useAPI<WinchSettings>(`/maintenance/winch/settings/incident-types/${props.type.id}/questions`, {
    method: 'PUT',
    body: {
      questions: rows.map(row => ({
        id: row.id, question: row.question.trim(), answerType: row.answerType, required: row.required,
        options: row.answerType === 'CHOICE' ? options(row) : []
      }))
    }
  })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('winch.questions.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('update', data.value as WinchSettings)
  emit('close')
}
</script>
