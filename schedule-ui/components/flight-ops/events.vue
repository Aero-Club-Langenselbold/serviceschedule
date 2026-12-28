<template>
  <ol class="divide-y divide-default rounded-lg border border-default" data-flight-events>
    <li v-for="event in day.events" :key="event.id" class="flex flex-wrap items-start gap-x-3 gap-y-1 p-3 text-sm" :data-flight-event="event.type">
      <span class="w-8 shrink-0 text-muted">{{ event.seq + 1 }}</span>
      <span class="w-14 shrink-0 font-medium tabular-nums">{{ formatTime(event.occurredAt) }}</span>
      <div class="min-w-48 flex-1">
        <p :class="event.correctedById ? 'text-muted line-through' : 'text-highlighted'">{{ describe(event, numbers) }}</p>
        <p v-if="event.type === 'CORRECTED' && !event.voided" class="text-highlighted">{{ describeCorrection(event, original(event), numbers) }} · {{ formatTime(event.occurredAt) }}</p>
        <p v-if="event.comment" class="text-muted">{{ $t('flightOps.correction.reasonShown', { reason: event.comment }) }}</p>
        <p v-if="event.correctedById" class="text-xs text-warning" data-corrected-by>
          {{ $t(correction(event)?.voided ? 'flightOps.correction.voidedBy' : 'flightOps.correction.correctedBy', { number: numbers.get(event.correctedById) }) }}
        </p>
        <p class="text-xs text-muted">
          {{ event.recordedBy ? $t('flightOps.recordedBy', { name: event.recordedBy, time: formatTime(event.recordedAt) }) : $t('flightOps.recordedAutomatically', { time: formatTime(event.recordedAt) }) }}
        </p>
      </div>
      <UButton
        v-if="day.correctable && correctable(event)" color="neutral" variant="ghost" size="sm" icon="i-lucide-pencil-line" :label="$t('flightOps.correction.button')"
        data-correct-event @click="$emit('correct', event)"
      />
    </li>
  </ol>
</template>

<script lang="ts" setup>
import type { FlightOpsDay, FlightOpsEvent } from '~/types/flight-operations'

/** The events of a day as they were entered, corrections next to what they correct (struck through, nothing is left out). */
const props = defineProps<{ day: FlightOpsDay }>()
defineEmits<{ correct: [event: FlightOpsEvent] }>()

const { formatTime, describe, describeCorrection, numbersOf } = useFlightOps()

const numbers = computed(() => numbersOf(props.day))
const original = (event: FlightOpsEvent) => props.day.events.find(item => item.id === event.refersToId)
const correction = (event: FlightOpsEvent) => props.day.events.find(item => item.id === event.correctedById)

const CORRECTABLE = ['DIRECTOR_TAKEN_OVER', 'INSTRUCTOR_SET', 'SECOND_INSTRUCTOR_SET', 'DIRECTION_SET', 'SECTOR_GRANTED', 'SECTOR_WITHDRAWN']
/** Events that can be corrected and were not taken back. */
const correctable = (event: FlightOpsEvent) => CORRECTABLE.includes(event.type) && !correction(event)?.voided
</script>
