<template>
  <section class="space-y-3 rounded-xl border border-default bg-default p-4" data-aircraft-head>
    <h2 class="font-semibold text-highlighted">{{ $t('flightPrep.aircraft.title') }}</h2>
    <UFormField v-if="choices.length" :label="$t('flightPrep.aircraft.choose')" :help="$t('flightPrep.aircraft.chooseHint')">
      <USelect :model-value="chosen" :items="items" class="w-full sm:max-w-sm" data-choose-aircraft @update:model-value="value => emit('choose', choices.find(item => item.id === value) ?? null)" />
    </UFormField>
    <div class="grid grid-cols-2 gap-3 sm:grid-cols-4">
      <UFormField :label="$t('flightPrep.aircraft.type')"><UInput :model-value="aircraft.type ?? ''" maxlength="100" class="w-full" data-aircraft-type @update:model-value="value => aircraft.type = String(value) || null" /></UFormField>
      <UFormField :label="$t('flightPrep.aircraft.registration')"><UInput :model-value="aircraft.registration ?? ''" maxlength="20" class="w-full" @update:model-value="value => aircraft.registration = String(value) || null" /></UFormField>
      <FlightPrepNumberField v-for="field in AIRCRAFT_FIELDS" :key="field.key" v-model="aircraft[field.key]" v-bind="field.limits" :label="$t(`flightPrep.aircraft.${field.key}`)" />
    </div>
    <p v-if="aircraft.deviations.length" class="text-sm text-muted" data-has-deviations>{{ $t('flightPrep.aircraft.hasDeviations') }}</p>
  </section>
</template>

<script lang="ts" setup>
import type { PrepAircraft, RouteAircraft } from '~/types/flight-preparation'

/** The head of the form: an aircraft of the club or another one entered by hand. */
const aircraft = defineModel<RouteAircraft>({ required: true })
const props = defineProps<{ choices: PrepAircraft[] }>()
const emit = defineEmits<{ choose: [aircraft: PrepAircraft | null] }>()

const { t } = useI18n()
const OTHER = 'other'
const chosen = computed(() => props.choices.find(item => item.registration === aircraft.value.registration && item.type === aircraft.value.type)?.id ?? OTHER)
const items = computed(() => [{ value: OTHER, label: t('flightPrep.aircraft.other') }, ...props.choices.map(item => ({ value: item.id, label: `${item.type} · ${item.registration}` }))])
</script>
