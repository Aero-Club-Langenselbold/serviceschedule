<template>
  <section v-if="section.trainings.length || section.addable" class="rounded-xl border border-default bg-default p-4" data-training>
    <h2 class="flex items-center gap-2 font-semibold text-highlighted">
      <UIcon name="i-lucide-graduation-cap" class="size-5 text-primary" />{{ $t('winch.training.title') }}
    </h2>
    <p class="mt-1 text-sm text-muted">{{ $t('winch.training.hint') }}</p>

    <ul v-if="section.trainings.length" class="mt-3 divide-y divide-default rounded-lg border border-default" data-trainings>
      <li v-for="training in section.trainings" :key="training.id" class="flex flex-wrap items-center gap-3 px-3 py-2" :data-training-entry="training.id">
        <span class="min-w-0 flex-1">
          <span class="block truncate font-medium text-highlighted" data-training-student>{{ training.student.name }}</span>
          <span class="text-xs text-muted">{{ $t('winch.training.instructor', { name: training.instructor.name }) }}</span>
        </span>
        <template v-if="training.editable">
          <UInputNumber
            v-model="launches[training.id]" :min="1" :max="MAX_LAUNCHES" size="sm" class="w-32"
            :aria-label="$t('winch.training.launchesOf', { name: training.student.name })" data-training-launches
          />
          <UButton
            icon="i-lucide-save" size="sm" color="neutral" variant="outline" :label="$t('common.save')" :loading="busy === training.id"
            :disabled="!launches[training.id] || launches[training.id] === training.launches" data-save-training @click="saveLaunches(training)"
          />
          <ConfirmationDialog
            variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
            :tooltip="$t('winch.training.remove', { name: training.student.name })" :modal-title="$t('winch.training.removeConfirm', { name: training.student.name })"
            :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(training)"
          />
        </template>
        <span v-else class="text-sm font-medium tabular-nums text-highlighted" data-training-count>
          {{ $t('winch.training.launches', training.launches) }}
        </span>
      </li>
    </ul>
    <p v-else class="mt-3 text-sm text-muted" data-no-trainings>{{ $t('winch.training.none') }}</p>

    <!-- a student at the side of an instructor; instructors enter only for themselves -->
    <form v-if="section.addable" class="mt-4 flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end" data-add-training @submit.prevent="add">
      <UFormField v-if="section.instructors.length > 1" :label="$t('winch.training.instructorLabel')" class="sm:w-56">
        <USelect v-model="instructorId" :items="instructorItems" class="w-full" data-training-instructor />
      </UFormField>
      <UFormField :label="$t('winch.training.student')" class="sm:w-56">
        <USelect v-model="studentId" :items="studentItems" :placeholder="$t('winch.training.chooseStudent')" class="w-full" data-training-student-select />
      </UFormField>
      <UFormField :label="$t('winch.training.launchesLabel')" class="sm:w-36">
        <UInputNumber v-model="newLaunches" :min="1" :max="MAX_LAUNCHES" class="w-full" data-training-new-launches />
      </UFormField>
      <UButton
        type="submit" icon="i-lucide-user-plus" :label="$t('winch.training.add')" :loading="busy === 'new'"
        :disabled="!studentId || !instructorId || !newLaunches" data-confirm-training
      />
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { WinchDay, WinchTraining } from '~/types/winch'

/**
 * Winch students at the side of an instructor on a day, with the launches ("Schlepps") they made. Instructors enter
 * their students today, winch book administrators for every instructor; the backend decides (addable/editable).
 */
const props = defineProps<{ detail: WinchDay }>()
const emit = defineEmits<{ update: [detail: WinchDay], failed: [error: any] }>()

/** Largest number of launches of a student on one day, as the backend accepts it. */
const MAX_LAUNCHES = 999

const { t } = useI18n()
const toast = useToast()

const section = computed(() => props.detail.training)
const launches = reactive<Record<string, number | null>>({})
const instructorId = ref<string | undefined>(undefined)
const studentId = ref<string | undefined>(undefined)
const newLaunches = ref<number | null>(1)
const busy = ref<string | null>(null)

const instructorItems = computed(() => section.value.instructors.map(person => ({ label: person.name ?? '', value: person.id })))
const studentItems = computed(() => section.value.students.map(person => ({ label: person.name ?? '', value: person.id })))

watch(section, (current) => {
  current.trainings.forEach((training) => { launches[training.id] = training.launches })
  // the own instructor (the only one for instructors) is preset
  if (!current.instructors.some(person => person.id === instructorId.value)) {
    instructorId.value = current.instructors[0]?.id
  }
}, { immediate: true })

const send = async (key: string, url: string, options: Record<string, unknown>) => {
  busy.value = key
  const { data, error } = await useAPI<WinchDay>(url, options)
  busy.value = null
  if (error.value) {
    if (error.value.statusCode === 409) {
      toast.add({ title: t('winch.training.duplicate'), icon: 'i-lucide-circle-alert', color: 'warning' })
    } else {
      emit('failed', error.value)
    }
    return false
  }
  emit('update', data.value as WinchDay)
  return true
}

const add = async () => {
  if (!studentId.value || !instructorId.value || !newLaunches.value) {
    return
  }
  const ok = await send('new', `/maintenance/winch/days/${props.detail.date}/trainings`, {
    method: 'POST', body: { studentId: studentId.value, instructorId: instructorId.value, launches: newLaunches.value }
  })
  if (ok) {
    toast.add({ title: t('winch.training.added'), icon: 'i-lucide-circle-check', color: 'primary' })
    studentId.value = undefined
    newLaunches.value = 1
  }
}

const saveLaunches = (training: WinchTraining) =>
  send(training.id, `/maintenance/winch/trainings/${training.id}`, { method: 'PUT', body: { launches: launches[training.id] } })

const remove = (training: WinchTraining) => send(training.id, `/maintenance/winch/trainings/${training.id}`, { method: 'DELETE' })
</script>
