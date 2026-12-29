<template>
  <div class="space-y-5 rounded-xl border border-default bg-default p-4" data-map-layers>
    <fieldset class="space-y-2" :disabled="!aviation">
      <legend class="mb-2 font-medium text-highlighted">{{ $t('flightPrep.layers.airspaces') }}</legend>
      <UCheckbox
        v-for="group in AIRSPACE_GROUPS" :key="group" :model-value="layers.groups.includes(group)" :disabled="!aviation" :data-layer="group" @update:model-value="value => toggle(group, value === true)"
      >
        <template #label>
          <span class="flex items-center gap-2"><span class="size-3 shrink-0 rounded-sm" :style="{ backgroundColor: `var(${AIRSPACE_COLORS[group]})` }" aria-hidden="true" />{{ $t(`flightPrep.groups.${group}`) }}</span>
        </template>
        <template v-if="HINTED.includes(group)" #description>{{ $t(`flightPrep.groupHints.${group}`) }}</template>
      </UCheckbox>
    </fieldset>
    <UFormField :label="$t('flightPrep.layers.below')" :help="$t('flightPrep.layers.belowHint')">
      <USelect v-model="layers.below" :items="heights" :disabled="!aviation" class="w-full" data-layer-below />
    </UFormField>
    <fieldset class="space-y-2">
      <legend class="mb-2 font-medium text-highlighted">{{ $t('flightPrep.layers.more') }}</legend>
      <UCheckbox v-model="layers.airfields" :label="$t('flightPrep.layers.airfields')" :disabled="!aviation" data-layer="airfields" />
      <UCheckbox v-model="layers.reportingPoints" :label="$t('flightPrep.layers.reportingPoints')" :disabled="!aviation" data-layer="reportingPoints" />
      <UCheckbox v-if="relief" v-model="layers.relief" :label="$t('flightPrep.layers.relief')" data-layer="relief" />
    </fieldset>
  </div>
</template>

<script lang="ts" setup>
import { AIRSPACE_GROUPS, type AirspaceGroup, type MapLayers } from '~/types/flight-preparation'

/** What the map shows. `aviation`: whether there are airspaces at all, `relief`: whether the club has the hill shading on. */
const layers = defineModel<MapLayers>({ required: true })
defineProps<{ aviation: boolean, relief: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

const HINTED: AirspaceGroup[] = ['CLASS_E', 'INFORMATION']
const heights = computed(() => HEIGHTS.map(value => ({ value, label: value ? t('flightPrep.layers.upTo', { height: formatHeight(value, locale.value) }) : t('flightPrep.layers.allHeights') })))

const toggle = (group: AirspaceGroup, on: boolean) => {
  layers.value.groups = AIRSPACE_GROUPS.filter(other => other === group ? on : layers.value.groups.includes(other))
}
</script>
