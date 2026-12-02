<template>
  <div class="relative w-full" :style="{ height: `${chartHeight}px` }" role="img" :aria-label="title" data-statistics-chart>
    <component :is="chartComponent" v-if="colors.length" :data="chartData" :options="chartOptions" />
  </div>
</template>

<script lang="ts" setup>
import { BarElement, CategoryScale, Chart, Legend, LinearScale, LineElement, PointElement, Tooltip, ArcElement, Filler } from 'chart.js'
import { Bar, Doughnut, Line } from 'vue-chartjs'
import type { ChartSeries } from '~/types/statistics'

/**
 * Chart of the statistics page (Chart.js). Series colours come from the categorical tokens --chart-1 … --chart-8 in
 * main.css, assigned per entity (ChartSeries.color), so filtering never repaints the remaining series. Marks are thin:
 * rounded bar ends, 2px lines, a 2px gap between stacked segments, recessive grid; a legend only with two or more series.
 * Every chart is accompanied by a table with the same numbers.
 */
Chart.register(BarElement, CategoryScale, LinearScale, LineElement, PointElement, ArcElement, Tooltip, Legend, Filler)

const props = withDefaults(defineProps<{
  type?: 'bar' | 'line' | 'doughnut'
  title: string
  labels: string[]
  series: ChartSeries[]
  stacked?: boolean
  horizontal?: boolean
  height?: number
  /** unit appended to the values in the tooltip */
  unit?: string
}>(), { type: 'bar', stacked: false, horizontal: false, height: 260, unit: '' })

const colors = ref<string[]>([])
const surface = ref('white')
const muted = ref('gray')
const grid = ref('lightgray')

// The tokens resolve to real colours only in the browser, so they are read once mounted.
onMounted(() => {
  const style = getComputedStyle(document.documentElement)
  const read = (name: string, fallback: string) => style.getPropertyValue(name).trim() || fallback
  colors.value = Array.from({ length: 8 }, (_, index) => read(`--chart-${index + 1}`, 'gray'))
  surface.value = read('--ui-bg', 'white')
  muted.value = read('--ui-text-muted', 'gray')
  grid.value = read('--ui-border', 'lightgray')
})

const color = (slot: number) => colors.value[(Math.max(1, slot) - 1) % 8] ?? 'gray'

// horizontal bars grow with the number of categories, so long lists of people stay readable
const chartHeight = computed(() => props.horizontal ? Math.max(120, props.labels.length * 32 + 60) : props.height)

const chartComponent = computed(() => ({ bar: Bar, line: Line, doughnut: Doughnut })[props.type])

const chartData = computed(() => {
  if (props.type === 'doughnut') {
    const values = props.series[0]?.data ?? []
    return {
      labels: props.labels,
      datasets: [{
        label: props.series[0]?.label ?? props.title,
        data: values,
        backgroundColor: props.labels.map((_, index) => color(props.series[index]?.color ?? index + 1)),
        borderColor: surface.value,
        borderWidth: 2
      }]
    }
  }
  return {
    labels: props.labels,
    datasets: props.series.map(series => ({
      label: series.label,
      data: series.data,
      backgroundColor: color(series.color),
      borderColor: props.type === 'line' ? color(series.color) : surface.value,
      borderWidth: props.type === 'line' ? 2 : (props.stacked ? { top: 2, right: 2, bottom: 0, left: 0 } : 0),
      borderRadius: props.type === 'bar' ? 4 : 0,
      borderSkipped: props.stacked ? false : 'start',
      maxBarThickness: 32,
      pointRadius: 4,
      pointHoverRadius: 6,
      pointBorderColor: surface.value,
      pointBorderWidth: 2,
      tension: 0.25
    }))
  }
})

const chartOptions = computed(() => {
  const legend = {
    display: props.type === 'doughnut' || props.series.length > 1,
    position: 'bottom' as const,
    labels: { color: muted.value, usePointStyle: true, boxWidth: 8, boxHeight: 8 }
  }
  const tooltip = {
    callbacks: {
      label: (context: any) => {
        // horizontal bars carry the value on x (y is the index of the category)
        const value = props.type === 'doughnut' ? context.parsed : (props.horizontal ? context.parsed?.x : context.parsed?.y)
        const name = props.type === 'doughnut' ? context.label : context.dataset.label
        return `${name}: ${typeof value === 'number' ? value.toLocaleString() : value}${props.unit ? ` ${props.unit}` : ''}`
      }
    }
  }
  if (props.type === 'doughnut') {
    return { responsive: true, maintainAspectRatio: false, cutout: '60%', plugins: { legend, tooltip } }
  }
  const valueAxis = {
    stacked: props.stacked,
    beginAtZero: true,
    border: { display: false },
    grid: { color: grid.value },
    ticks: { color: muted.value, precision: 0 }
  }
  const categoryAxis = {
    stacked: props.stacked,
    border: { color: grid.value },
    grid: { display: false },
    ticks: { color: muted.value, autoSkip: !props.horizontal }
  }
  return {
    responsive: true,
    maintainAspectRatio: false,
    indexAxis: props.horizontal ? 'y' as const : 'x' as const,
    interaction: { mode: 'index' as const, intersect: false, axis: props.horizontal ? 'y' as const : 'x' as const },
    plugins: { legend, tooltip },
    scales: props.horizontal ? { x: valueAxis, y: categoryAxis } : { x: categoryAxis, y: valueAxis }
  }
})
</script>
