<template>
  <section class="space-y-3 rounded-xl border border-default bg-default p-4" data-converter>
    <h2 class="font-semibold text-highlighted">{{ $t('flightPrep.converter.title') }}</h2>
    <USelect v-model="pair" :items="items" class="w-full sm:w-64" :aria-label="$t('flightPrep.converter.title')" data-converter-pair />
    <div class="flex items-end gap-2">
      <FlightPrepNumberField :model-value="left" :label="units[0]" :min="-1000000" :max="1000000" class="flex-1" data-converter-left @update:model-value="value => { left = value; right = round(value, factor) }" />
      <span class="pb-2 text-muted" aria-hidden="true">=</span>
      <FlightPrepNumberField :model-value="right" :label="units[1]" :min="-1000000" :max="1000000" class="flex-1" data-converter-right @update:model-value="value => { right = value; left = round(value, 1 / factor) }" />
    </div>
    <p class="text-sm text-muted"><span class="font-medium">{{ $t('flightPrep.converter.rule') }}</span> {{ $t(`flightPrep.converter.rules.${pair}`) }}</p>
  </section>
</template>

<script lang="ts" setup>
/** Converts with the exact factors, the rule of thumb of the form is only named. */
const PAIRS = {
  speed: ['kt', 'km/h', UNIT_FACTORS.kmhPerKt],
  distance: ['NM', 'km', UNIT_FACTORS.kmPerNm],
  mph: ['mph', 'km/h', UNIT_FACTORS.kmhPerMph],
  height: ['m', 'ft', 1 / UNIT_FACTORS.metresPerFoot],
  climb: ['m/s', 'ft/min', 1 / UNIT_FACTORS.msPerFtMin]
} as const

const pair = ref<keyof typeof PAIRS>('speed')
const left = ref<number | null>(null)
const right = ref<number | null>(null)
const items = Object.entries(PAIRS).map(([value, [from, to]]) => ({ value, label: `${from} ↔ ${to}` }))
const units = computed(() => PAIRS[pair.value].slice(0, 2) as string[])
const factor = computed(() => PAIRS[pair.value][2])
const round = (value: number | null, by: number) => value === null ? null : Math.round(value * by * 100) / 100
watch(pair, () => { right.value = round(left.value, factor.value) })
</script>
