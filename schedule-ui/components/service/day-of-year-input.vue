<template>
  <div class="flex gap-2">
    <USelect
      v-model="day"
      :items="dayItems"
      :placeholder="$t('service.day')"
      :aria-label="`${label}: ${$t('service.day')}`"
      class="w-20 shrink-0"
    />
    <USelect
      v-model="month"
      :items="monthItems"
      :placeholder="$t('service.month')"
      :aria-label="`${label}: ${$t('service.month')}`"
      class="min-w-0 flex-1"
    />
  </div>
</template>

<script lang="ts" setup>
// A day of the year without year (MM-DD), picked as day and month.
const model = defineModel<string>({ default: '' })
defineProps<{ label: string }>()

const day = ref<string>()
const month = ref<string>()
const monthItems = useMonthItems()

const dayItems = computed(() => Array.from({ length: month.value ? daysInMonth(Number(month.value)) : 31 }, (_, i) => {
  const value = String(i + 1).padStart(2, '0')
  return { value, label: String(i + 1) }
}))

watch(model, value => {
  if (isDayOfYear(value)) {
    [month.value, day.value] = value.split('-')
  }
}, { immediate: true })

watch([day, month], ([d, m]) => {
  if (!d || !m) return
  const max = daysInMonth(Number(m))
  if (Number(d) > max) {
    // e.g. 31 and then April: the last day of the month
    day.value = String(max).padStart(2, '0')
    return
  }
  const value = `${m}-${d}`
  if (value !== model.value) model.value = value
})
</script>
