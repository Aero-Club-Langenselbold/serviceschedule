<template>
  <div
    class="relative h-3 w-full overflow-hidden rounded-full bg-elevated"
    role="img"
    :aria-label="label"
  >
    <span
      v-for="month in monthItems.slice(1)"
      :key="month.value"
      class="absolute inset-y-0 w-px bg-default"
      :style="{ left: percent(month.start) }"
      aria-hidden="true"
    />
    <span
      v-for="(segment, index) in segments"
      :key="index"
      class="absolute inset-y-0"
      :class="highlight ? 'bg-warning' : 'bg-primary'"
      :style="{ left: percent(segment.start), width: percent(segment.end - segment.start) }"
      aria-hidden="true"
    />
  </div>
</template>

<script lang="ts" setup>
// Where in the year a setting applies: a bar from January to December with the covered days filled.
const props = defineProps<{ from: string, to: string, label: string, highlight?: boolean }>()

const monthItems = useMonthItems()
const segments = computed(() => rangeSegments(props.from, props.to))
const percent = (days: number) => `${(days / DAYS_PER_YEAR) * 100}%`
</script>
