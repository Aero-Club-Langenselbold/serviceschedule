<template>
  <UModal v-model:open="open" :title="$t('flightOps.instructor.title')" :ui="{ content: 'sm:max-w-lg' }">
    <template #actions>
      <HelpButton topic="operations/flight-operations#instructors" dialog />
    </template>
    <template #body>
      <form id="flight-instructors-form" class="space-y-4" @submit.prevent="save">
        <UFormField :label="$t('flightOps.instructor.label')" :help="$t('flightOps.instructor.hint')">
          <USelect v-model="first" :items="items(day.instructor)" class="w-full" data-instructor-first />
        </UFormField>
        <UFormField
          :label="$t('flightOps.instructor.second')" :help="$t('flightOps.instructor.secondHint')"
          :error="invalid ? $t('flightOps.instructor.secondInvalid') : undefined"
        >
          <USelect v-model="second" :items="items(day.secondInstructor)" class="w-full" data-instructor-second />
        </UFormField>
        <UFormField :label="$t('flightOps.time')" :help="$t('flightOps.timeHint')">
          <UInput v-model="time" type="time" class="w-36" data-instructor-time />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="flight-instructors-form" icon="i-lucide-save" :label="$t('common.save')" :loading="saving"
          :disabled="invalid || unchanged" data-instructor-save
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { FlightOpsDay } from '~/types/flight-operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

/** The flight instructor of the day and a second one, from now on (or from a time earlier today). */
const props = defineProps<{ day: FlightOpsDay }>()
const emit = defineEmits<{ saved: [day: FlightOpsDay] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { momentOf } = useFlightOps()

const first = ref<string>(NO_SELECTION)
const second = ref<string>(NO_SELECTION)
const time = ref('')
const saving = ref(false)

const idOf = (person: FlightOpsDay['instructor']) => person?.id ?? NO_SELECTION

/** Everybody to choose from; who is it now stays offered, also without the role by now. */
const items = (current: FlightOpsDay['instructor']) => [
  { label: t('flightOps.instructor.nobody'), value: NO_SELECTION },
  ...(current?.id && !props.day.instructors.some(person => person.id === current.id) ? [current] : [])
    .concat(props.day.instructors).map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id! }))
]

// a second one needs another first one
const invalid = computed(() => second.value !== NO_SELECTION && (first.value === NO_SELECTION || first.value === second.value))
const unchanged = computed(() => first.value === idOf(props.day.instructor) && second.value === idOf(props.day.secondInstructor))

watch(open, (isOpen) => {
  if (isOpen) {
    first.value = idOf(props.day.instructor)
    second.value = idOf(props.day.secondInstructor)
    time.value = ''
  }
}, { immediate: true })

const save = async () => {
  if (invalid.value || unchanged.value) {
    return
  }
  saving.value = true
  const { data, error } = await useAPI<FlightOpsDay>('/operations/flight/today/instructors', {
    method: 'POST',
    body: {
      instructorId: first.value === NO_SELECTION ? null : first.value,
      secondInstructorId: second.value === NO_SELECTION ? null : second.value,
      occurredAt: momentOf(props.day.date, time.value)
    }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t(error.value?.statusCode === 409 ? 'flightOps.conflict' : 'flightOps.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value)
}
</script>
