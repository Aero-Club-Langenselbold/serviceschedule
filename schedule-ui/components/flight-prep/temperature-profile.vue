<template>
  <div class="grid gap-4 sm:grid-cols-2" data-temperature-profile>
    <figure class="space-y-2">
      <svg :viewBox="`0 0 ${WIDTH} ${HEIGHT}`" class="w-full" role="img" :aria-label="$t('flightPrep.weather.profile')">
        <g v-for="height in heightLines" :key="height">
          <line :x1="LEFT" :x2="WIDTH - RIGHT" :y1="y(height)" :y2="y(height)" class="stroke-(--ui-border)" />
          <text :x="LEFT - 6" :y="y(height) + 4" text-anchor="end" class="fill-(--ui-text-muted) text-[11px]">{{ height.toLocaleString(locale) }}</text>
        </g>
        <g v-for="degrees in degreeLines" :key="degrees">
          <line :x1="x(degrees)" :x2="x(degrees)" :y1="TOP" :y2="HEIGHT - BOTTOM" class="stroke-(--ui-border)" :stroke-width="degrees === 0 ? 2 : 1" />
          <text :x="x(degrees)" :y="HEIGHT - BOTTOM + 14" text-anchor="middle" class="fill-(--ui-text-muted) text-[11px]">{{ degrees }}°</text>
        </g>
        <polyline v-for="line in LINES" :key="line.key" :points="points(line.key)" fill="none" stroke-width="2.5" stroke-linejoin="round" :stroke="line.color" :stroke-dasharray="line.dash" :data-line="line.key" />
      </svg>
      <figcaption class="flex flex-wrap gap-x-4 text-xs text-muted">
        <span v-for="line in LINES" :key="line.key" class="flex items-center gap-1.5">
          <svg width="22" height="6" aria-hidden="true"><line x1="0" x2="22" y1="3" y2="3" stroke-width="2.5" :stroke="line.color" :stroke-dasharray="line.dash" /></svg>{{ $t(`flightPrep.weather.${line.key}`) }}
        </span>
        <span>{{ $t('flightPrep.weather.profileAxes') }}</span>
      </figcaption>
    </figure>
    <div class="overflow-x-auto">
      <table class="w-full text-sm tabular-nums">
        <thead><tr class="border-b border-default text-left text-muted"><th class="py-1 pr-3 font-medium">{{ $t('flightPrep.weather.heightMsl') }}</th><th class="py-1 pr-3 font-medium">{{ $t('flightPrep.weather.temperature') }}</th><th class="py-1 pr-3 font-medium">{{ $t('flightPrep.weather.dewPoint') }}</th><th class="py-1 font-medium">{{ $t('flightPrep.weather.wind') }}</th></tr></thead>
        <tbody>
          <tr v-for="level in [...levels].reverse()" :key="level.height" class="border-b border-default" data-profile-level>
            <td class="py-1 pr-3">{{ level.height.toLocaleString(locale) }} m</td><td class="py-1 pr-3">{{ degree(level.temperature) }}</td><td class="py-1 pr-3">{{ degree(level.dewPoint) }}</td><td class="py-1 whitespace-nowrap">{{ formatWind(level.wind) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { ProfileLevel } from '~/types/flight-preparation'

/** Temperature and dew point over the height, as lines and as numbers. */
const props = defineProps<{ levels: ProfileLevel[] }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const degree = (value: number | null) => value === null ? '–' : `${value.toLocaleString(locale.value, { minimumFractionDigits: 1, maximumFractionDigits: 1 })} °C`

const [WIDTH, HEIGHT, LEFT, RIGHT, TOP, BOTTOM] = [360, 280, 46, 10, 10, 22]
// also told apart without colours
const LINES = [{ key: 'temperature', color: 'var(--chart-2)', dash: undefined }, { key: 'dewPoint', color: 'var(--chart-1)', dash: '6 4' }] as const

const STEP_METRES = 1000
const top = computed(() => Math.ceil(Math.max(STEP_METRES, ...props.levels.map(level => level.height)) / STEP_METRES) * STEP_METRES)
const heightLines = computed(() => Array.from({ length: top.value / STEP_METRES + 1 }, (_, index) => index * STEP_METRES))
const range = computed(() => {
  const values = props.levels.flatMap(level => [level.temperature, level.dewPoint]).filter(value => value !== null)
  return { from: Math.floor(Math.min(0, ...values) / 10) * 10, to: Math.ceil(Math.max(10, ...values) / 10) * 10 }
})
const degreeLines = computed(() => Array.from({ length: (range.value.to - range.value.from) / 10 + 1 }, (_, index) => range.value.from + index * 10))
const x = (degrees: number) => LEFT + (degrees - range.value.from) / (range.value.to - range.value.from) * (WIDTH - LEFT - RIGHT)
const y = (metres: number) => HEIGHT - BOTTOM - metres / top.value * (HEIGHT - TOP - BOTTOM)
const points = (key: 'temperature' | 'dewPoint') => props.levels.filter(level => level[key] !== null).map(level => `${x(level[key]!).toFixed(1)},${y(level.height).toFixed(1)}`).join(' ')
</script>
