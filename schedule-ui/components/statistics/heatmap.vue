<template>
  <div class="overflow-x-auto" data-statistics-heatmap>
    <table class="w-full min-w-[40rem] table-fixed border-separate border-spacing-0.5 text-xs" :aria-label="title">
      <thead>
        <tr>
          <th class="w-10"><span class="sr-only">{{ $t('statistics.alarm.weekday') }}</span></th>
          <th v-for="hour in 24" :key="hour" class="font-normal text-muted tabular-nums" scope="col">
            {{ (hour - 1) % 3 === 0 ? hour - 1 : '' }}<span v-if="(hour - 1) % 3 !== 0" class="sr-only">{{ hour - 1 }}</span>
          </th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, day) in values" :key="day">
          <th class="pr-2 text-left font-normal text-muted" scope="row">{{ weekdayLabel(day + 1) }}</th>
          <td
            v-for="(value, hour) in row" :key="hour"
            class="h-6 rounded-sm text-center tabular-nums"
            :class="value ? (share(value) > 0.55 ? 'text-inverted' : 'text-highlighted') : 'text-transparent'"
            :style="{ backgroundColor: value ? `color-mix(in oklab, var(--ui-primary) ${Math.round(15 + share(value) * 85)}%, transparent)` : 'var(--ui-bg-elevated)' }"
            :title="`${weekdayLabel(day + 1)} ${hour}:00–${hour + 1}:00: ${value}`"
            :data-cell="`${day}-${hour}`"
          >
            {{ value || '' }}
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script lang="ts" setup>
/** Weekday × hour matrix in a single hue (more = darker); every cell shows its number. */
const props = defineProps<{
  title: string
  /** 7 rows (Monday first) × 24 hours */
  values: number[][]
}>()

const { weekdayLabel } = useStatistics()
const max = computed(() => Math.max(1, ...props.values.flat()))
const share = (value: number) => value / max.value
</script>
