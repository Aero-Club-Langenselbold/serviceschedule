<template>
  <div class="space-y-1 text-xs text-muted" data-weather-source>
    <p v-if="problem" class="text-sm" :class="problem === 'OFF' ? 'text-muted' : 'text-error'" role="status" data-weather-problem>{{ $t(problem === 'OFF' ? 'flightPrep.weather.off' : `flightPrep.weather.problems.${problem}`) }}</p>
    <p v-for="run in runs" :key="run.model" :data-run="run.model">
      {{ run.run ? $t('flightPrep.weather.run', { model: MODEL_NAMES[run.model], time: formatTimes(run.run, locale) }) : $t('flightPrep.weather.unknownRun', { model: MODEL_NAMES[run.model] }) }}
      <UBadge v-if="run.outdated" color="error" variant="subtle" size="sm" :label="$t('flightPrep.weather.outdated')" data-run-outdated />
    </p>
    <p v-if="runs.length">
      {{ $t('flightPrep.weather.source') }}
      <ULink to="https://open-meteo.com/" target="_blank" rel="noopener noreferrer" class="underline">Open-Meteo</ULink> (CC BY 4.0){{ $t('flightPrep.weather.changed') }}
    </p>
  </div>
</template>

<script lang="ts" setup>
import type { RunInfo, WeatherProblem } from '~/types/flight-preparation'

/** Stands below every forecast: where it comes from, which model and which run, and what is wrong with it. */
defineProps<{ runs: RunInfo[], problem?: WeatherProblem | null }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
</script>
