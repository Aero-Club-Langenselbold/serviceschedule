<template>
  <UModal v-model:open="open" :title="event ? $t('flightOps.correction.title', { number: event.seq + 1 }) : ''" :ui="{ content: 'sm:max-w-lg' }">
    <template #actions>
      <HelpButton topic="operations/flight-operations#corrections" dialog />
    </template>
    <template #body>
      <form v-if="event" id="flight-correction-form" class="space-y-4" @submit.prevent="save">
        <p class="rounded-lg bg-elevated p-3 text-sm" data-correction-original>{{ formatTime(current!.occurredAt) }} · {{ describeCorrection(current!, event, numbersOf(day)) }}</p>
        <USwitch
          v-if="event.type !== 'SECTOR_WITHDRAWN'" v-model="voided" :label="$t('flightOps.correction.void')" :description="$t('flightOps.correction.voidHint')"
          data-correction-void
        />
        <template v-if="!voided">
          <UFormField :label="$t('flightOps.time')">
            <UInput v-model="time" type="time" class="w-36" data-correction-time />
          </UFormField>
          <UFormField v-if="event.type === 'DIRECTION_SET'" :label="$t('flightOps.direction.label')">
            <USelect v-model="directionId" :items="directionItems" class="w-full" data-correction-direction />
          </UFormField>
          <UFormField v-if="isInstructor" :label="$t('flightOps.instructor.label')">
            <USelect v-model="instructorId" :items="instructorItems" class="w-full" data-correction-instructor />
          </UFormField>
          <template v-if="event.type === 'SECTOR_GRANTED'">
            <UFormField :label="$t('flightOps.release.lower')">
              <div class="flex flex-wrap items-center gap-3">
                <USwitch v-model="ground" :label="$t('flightOps.altitude.ground')" data-correction-ground />
                <FlightOpsAltitudeInput v-model="lower" :label="$t('flightOps.release.lower')" :ground="ground" />
              </div>
            </UFormField>
            <UFormField :label="$t('flightOps.release.upper')">
              <FlightOpsAltitudeInput v-model="upper" :label="$t('flightOps.release.upper')" />
            </UFormField>
          </template>
          <UFormField v-if="event.type === 'SECTOR_GRANTED' || event.type === 'SECTOR_WITHDRAWN'" :label="$t('flightOps.release.contact')">
            <UInput v-model="contact" maxlength="200" class="w-full" data-correction-contact />
          </UFormField>
        </template>
        <UFormField :label="$t('flightOps.correction.reason')" :help="$t('flightOps.correction.reasonHint')" required>
          <UTextarea v-model="comment" maxlength="500" :rows="2" class="w-full" data-correction-reason />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="flight-correction-form" icon="i-lucide-pencil-line" :label="$t('flightOps.correction.save')" :loading="saving"
          :disabled="!comment.trim()" data-correction-save
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Altitude, FlightOpsDay, FlightOpsEvent } from '~/types/flight-operations'

/**
 * Corrects an event: a new event that says what it should have been (time, instructor, direction, limits, contact) or takes it back,
 * always with the reason. The original stays in the record.
 */
const props = defineProps<{ day: FlightOpsDay, event: FlightOpsEvent | null }>()
const emit = defineEmits<{ saved: [day: FlightOpsDay] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { formatTime, timeOf, momentOf, describeCorrection, numbersOf } = useFlightOps()

const voided = ref(false)
const time = ref('')
const directionId = ref<string | undefined>()
const instructorId = ref<string | undefined>()
const ground = ref(true)
const lower = ref<Altitude | null>(null)
const upper = ref<Altitude | null>(null)
const contact = ref('')
const comment = ref('')
const saving = ref(false)

/** The event as it stands now: its latest correction, else itself. */
const current = computed(() => {
  const correctedBy = props.event?.correctedById
  return (correctedBy ? props.day.events.find(item => item.id === correctedBy) : undefined) ?? props.event
})

const directionItems = computed(() => props.day.directions.map(direction => ({ label: direction.name, value: direction.id })))

const isInstructor = computed(() => props.event?.type === 'INSTRUCTOR_SET' || props.event?.type === 'SECOND_INSTRUCTOR_SET')
const instructorItems = computed(() => props.day.instructors.map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id! })))

watch(open, (isOpen) => {
  const now = current.value
  if (isOpen && now) {
    voided.value = false
    time.value = timeOf(now.occurredAt)
    directionId.value = props.day.directions.find(direction => direction.name === now.direction)?.id
    instructorId.value = props.day.instructors.find(person => person.name === now.instructor)?.id ?? undefined
    ground.value = !now.lower
    lower.value = now.lower
    upper.value = now.upper
    contact.value = now.contact ?? ''
    comment.value = ''
  }
}, { immediate: true })

const save = async () => {
  const event = props.event
  if (!event || !comment.value.trim()) {
    return
  }
  const body: Record<string, unknown> = { voided: voided.value, comment: comment.value.trim() }
  if (!voided.value) {
    body.occurredAt = momentOf(props.day.date, time.value)
    if (event.type === 'DIRECTION_SET') {
      body.directionId = directionId.value
    }
    if (isInstructor.value && instructorId.value) {
      body.instructorId = instructorId.value
    }
    if (event.type === 'SECTOR_GRANTED') {
      body.lower = ground.value ? null : lower.value
      body.upper = upper.value
    }
    if (contact.value.trim()) {
      body.contact = contact.value.trim()
    }
  }
  saving.value = true
  const { data, error } = await useAPI<FlightOpsDay>(`/operations/flight/days/${props.day.date}/events/${event.id}/correct`, { method: 'POST', body })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t(error.value?.statusCode === 409 ? 'flightOps.conflict' : 'flightOps.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value)
}
</script>
