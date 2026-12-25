<template>
  <div class="flex gap-2">
    <UInput
      v-model="value" type="number" inputmode="numeric" min="0" :max="ALTITUDE_MAX[unit]" class="w-28" :aria-label="label" :disabled="ground"
      :placeholder="ground ? $t('flightOps.altitude.ground') : undefined" data-altitude-value
    />
    <USelect v-model="unit" :items="unitItems" class="w-32" :aria-label="$t('flightOps.release.unit')" :disabled="ground" data-altitude-unit />
  </div>
</template>

<script lang="ts" setup>
import type { Altitude, AltitudeUnit } from '~/types/flight-operations'
import { ALTITUDE_MAX, ALTITUDE_UNITS } from '~/composables/useFlightOps'

/** An altitude with its unit (flight level or feet MSL); `ground` disables it (the lower limit GND). */
defineProps<{ label: string, ground?: boolean }>()
const model = defineModel<Altitude | null>({ default: null })

const { t } = useI18n()
const unitItems = computed(() => ALTITUDE_UNITS.map(unit => ({ label: t(`flightOps.units.${unit}`), value: unit })))

const unit = ref<AltitudeUnit>(model.value?.unit ?? 'FL')
watch(model, (next) => {
  if (next) {
    unit.value = next.unit
  }
})
watch(unit, (next) => {
  if (model.value && model.value.unit !== next) {
    model.value = { ...model.value, unit: next }
  }
})

const value = computed<number | undefined>({
  get: () => model.value?.value,
  set: (next) => {
    model.value = next === undefined || next === null || String(next) === '' || Number.isNaN(Number(next)) ? null : { value: Number(next), unit: unit.value }
  }
})
</script>
