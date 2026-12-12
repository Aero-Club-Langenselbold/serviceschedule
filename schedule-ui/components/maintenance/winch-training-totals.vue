<template>
  <UModal v-model:open="open" :title="student ? $t('winchTraining.totals.titleOf', { name: student.member.name }) : $t('winchTraining.totals.title')">
    <template #actions>
      <HelpButton topic="operations/winch-training#totals" dialog />
    </template>
    <template #body>
      <form v-if="student" id="winch-training-totals" class="space-y-4" @submit.prevent="save">
        <p class="text-sm text-muted">{{ $t('winchTraining.totals.hint') }}</p>
        <p class="text-sm text-default" data-recorded>
          {{ $t('winchTraining.totals.recorded', { launches: $t('winchTraining.launches', student.recordedLaunches), days: $t('winchTraining.days', student.recordedDays) }) }}
        </p>
        <div class="flex flex-col gap-4 sm:flex-row">
          <UFormField :label="$t('winchTraining.totals.launches')" required>
            <UInputNumber
              v-model="launches" :min="0" :max="MAX_LAUNCHES" :increment="false" :decrement="false" class="w-40" autofocus
              data-testid="totals-launches"
            />
          </UFormField>
          <UFormField :label="$t('winchTraining.totals.days')" required :error="dayError ?? undefined">
            <UInputNumber v-model="days" :min="0" :max="MAX_DAYS" :increment="false" :decrement="false" class="w-40" data-testid="totals-days" />
          </UFormField>
        </div>
        <UButton
          icon="i-lucide-rotate-ccw" color="neutral" variant="outline" :label="$t('winchTraining.totals.reset')" data-reset
          @click="launches = 0; days = 0"
        />
        <p class="text-xs text-muted">{{ $t('winchTraining.totals.resetHint') }}</p>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="winch-training-totals" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!valid" data-save />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { WinchStudentSummary, WinchTrainingOverview } from '~/types/winch'

/**
 * Sets the totals of a winch student (launches and days), e.g. taken over from an earlier system, or 0 after a long
 * break. The backend stores only a correction, so later entries of the winch book count on from these totals.
 */
const props = defineProps<{ student: WinchStudentSummary | null }>()
const emit = defineEmits<{ saved: [overview: WinchTrainingOverview] }>()
const open = defineModel<boolean>('open', { default: false })

const MAX_LAUNCHES = 99_999
const MAX_DAYS = 9_999

const { t } = useI18n()
const toast = useToast()

// UInputNumber clears to null
const launches = ref<number | null>(null)
const days = ref<number | null>(null)
const saving = ref(false)

// every day needs at least one launch
const dayError = computed(() => launches.value != null && days.value != null
  && (days.value > launches.value || (launches.value > 0 && days.value === 0))
  ? t('winchTraining.totals.dayError')
  : null)
const valid = computed(() => launches.value != null && days.value != null && launches.value >= 0 && launches.value <= MAX_LAUNCHES
  && days.value >= 0 && days.value <= MAX_DAYS && !dayError.value)

watch(open, (isOpen) => {
  if (isOpen) {
    launches.value = props.student?.launches ?? 0
    days.value = props.student?.days ?? 0
  }
}, { immediate: true })

const save = async () => {
  if (!props.student || !valid.value) {
    return
  }
  saving.value = true
  const { data, error } = await useAPI<WinchTrainingOverview>(`/winch-training/students/${props.student.member.id}/totals`, {
    method: 'PUT', body: { launches: launches.value, days: days.value }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('winchTraining.totals.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('winchTraining.totals.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('saved', data.value)
}
</script>
