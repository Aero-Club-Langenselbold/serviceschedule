<template>
  <div class="space-y-4" data-aircraft-values>
    <div class="grid grid-cols-2 gap-3" :class="{ 'sm:grid-cols-3': !narrow }">
      <FlightPrepNumberField v-for="field in AIRCRAFT_FIELDS" :key="field.key" v-model="values[field.key]" v-bind="field.limits" :label="$t(`flightPrep.aircraft.${field.key}`)" :data-form-field="field.key" />
    </div>
    <fieldset class="space-y-3 rounded-lg border border-default p-3" data-ballast>
      <USwitch :model-value="!!values.ballast" :label="$t('flightPrep.aircraft.ballast')" :description="$t('flightPrep.aircraft.ballastHint')" data-ballast-switch @update:model-value="value => values.ballast = value ? emptyBallast() : null" />
      <div v-if="values.ballast" class="grid grid-cols-2 gap-3" :class="{ 'sm:grid-cols-3': !narrow }">
        <FlightPrepNumberField v-model="values.ballast.litres" whole :label="`${$t('flightPrep.aircraft.waterBallast')} *`" :min="1" :max="1000" unit="l" data-ballast-field="litres" />
        <FlightPrepNumberField
          v-for="field in AIRCRAFT_FIELDS" :key="field.key" v-model="values.ballast[field.key]" v-bind="field.limits" :label="$t(`flightPrep.aircraft.${field.key}`)" :placeholder="values[field.key]?.toLocaleString($t('app.dateLocale'))"
          :data-ballast-field="field.key"
        />
      </div>
    </fieldset>
    <fieldset class="space-y-2">
      <legend class="font-medium text-highlighted">{{ $t('flightPrep.aircraft.deviations') }}</legend>
      <p class="text-sm text-muted">{{ $t('flightPrep.aircraft.deviationsHint') }}</p>
      <div v-for="(row, index) in values.deviations" :key="index" class="flex items-end gap-2" :data-deviation="index">
        <FlightPrepNumberField v-model="row.heading" whole :label="$t('flightPrep.sheet.magneticHeading')" :max="360" unit="°" class="flex-1" />
        <FlightPrepNumberField v-model="row.deviation" :label="$t('flightPrep.sheet.deviation')" :min="-90" :max="90" unit="°" class="flex-1" />
        <UButton color="error" variant="ghost" icon="i-lucide-x" :aria-label="$t('flightPrep.aircraft.removeDeviation')" @click="values.deviations.splice(index, 1)" />
      </div>
      <div class="flex flex-wrap gap-2">
        <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('flightPrep.aircraft.addDeviation')" :disabled="values.deviations.length >= 36" data-add-deviation @click="values.deviations.push({ heading: null, deviation: null })" />
        <UButton v-if="!values.deviations.length" size="sm" color="neutral" variant="outline" :label="$t('flightPrep.aircraft.everyThirty')" data-every-thirty @click="values.deviations = Array.from({ length: 12 }, (_, index) => ({ heading: index * 30, deviation: null }))" />
      </div>
      <p v-if="hasDuplicateHeading(values.deviations)" class="text-sm text-error" role="alert">{{ $t('flightPrep.aircraft.duplicateHeading') }}</p>
    </fieldset>
  </div>
</template>

<script lang="ts" setup>
/** Performance, also with water ballast, and deviation table of an aircraft. */
const values = defineModel<AircraftValues>({ required: true })
defineProps<{ narrow?: boolean }>()
</script>
