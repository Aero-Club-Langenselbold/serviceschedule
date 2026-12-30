<template>
  <span class="flex flex-wrap gap-1">
    <UBadge color="neutral" variant="subtle" size="sm" :label="$t('flightPrep.thermals.estimate')" data-estimate />
    <UBadge v-if="step.uncertain" color="warning" variant="subtle" size="sm" :label="$t('flightPrep.thermals.uncertain')" data-uncertain />
    <UBadge v-if="step.interpolated" color="warning" variant="subtle" size="sm" :label="$t('flightPrep.thermals.interpolated')" data-interpolated />
  </span>
</template>

<script lang="ts" setup>
import type { ThermalStep } from '~/types/flight-preparation'

/** How far the thermals of an hour can be relied on; stands beside every display of them. */
defineProps<{ step: ThermalStep }>()
</script>
