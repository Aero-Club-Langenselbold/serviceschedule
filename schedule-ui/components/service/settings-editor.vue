<template>
  <ol class="space-y-3">
    <li
      v-for="(setting, index) in settings"
      :key="index"
      class="rounded-lg border bg-default p-3 sm:p-4"
      :class="overlaps.has(index) ? 'border-warning' : 'border-default'"
      data-setting
    >
      <div class="mb-3 flex items-center justify-between gap-3">
        <h3 class="text-sm font-semibold text-highlighted">{{ $t('service.settingNumber', { number: index + 1 }) }}</h3>
        <UButton
          color="error"
          variant="ghost"
          icon="i-lucide-trash"
          :label="$t('service.removeSetting')"
          @click="$emit('remove', index)"
        />
      </div>

      <fieldset class="space-y-3">
        <legend class="sr-only">{{ $t('service.period') }}</legend>
        <div class="grid gap-3 sm:grid-cols-2">
          <UFormField :label="$t('service.rangeFrom')">
            <ServiceDayOfYearInput v-model="setting.rangeFrom" :label="$t('service.rangeFrom')" />
          </UFormField>
          <UFormField :label="$t('service.rangeTo')">
            <ServiceDayOfYearInput v-model="setting.rangeTo" :label="$t('service.rangeTo')" />
          </UFormField>
        </div>
        <div v-if="isDayOfYear(setting.rangeFrom) && isDayOfYear(setting.rangeTo)" class="space-y-1">
          <ServiceYearTimeline :from="setting.rangeFrom" :to="setting.rangeTo" :label="rangeLabel(setting)" :highlight="overlaps.has(index)" />
          <p class="text-xs text-muted">
            {{ rangeLabel(setting) }}<template v-if="rangeWrapsYear(setting.rangeFrom, setting.rangeTo)"> · {{ $t('service.wrapsYear') }}</template>
          </p>
        </div>
      </fieldset>

      <div class="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-3">
        <UFormField :label="$t('service.startTime')">
          <UInput v-model="setting.startTime" type="time" class="w-full" />
        </UFormField>
        <UFormField :label="$t('service.endTime')">
          <UInput v-model="setting.endTime" type="time" class="w-full" />
        </UFormField>
        <UFormField :label="$t('service.mandatoryAssignees')">
          <UInput v-model.number="setting.mandatoryAssignees" type="number" min="0" class="w-full" />
        </UFormField>
      </div>

      <fieldset class="mt-3">
        <legend class="mb-2 text-sm font-medium text-default">{{ $t('service.days') }}</legend>
        <div class="flex flex-wrap gap-x-5 gap-y-2">
          <UCheckbox v-for="day in SERVICE_DAY_TYPES" :key="day" v-model="setting[day]" :label="$t(`service.${day}`)" />
        </div>
      </fieldset>
    </li>
  </ol>
  <UAlert
    v-if="overlaps.size"
    class="mt-3"
    color="warning"
    variant="subtle"
    icon="i-lucide-triangle-alert"
    :title="$t('service.overlapTitle')"
    :description="$t('service.overlapDescription')"
  />
</template>

<script lang="ts" setup>
import type { Settings } from '~/types/settings'

const props = defineProps<{
  settings: Settings[]
}>()

defineEmits<{
  remove: [index: number]
}>()

const { locale } = useI18n()
const overlaps = computed(() => overlappingSettings(props.settings))
const rangeLabel = (setting: Settings) => `${formatDayOfYear(setting.rangeFrom, locale.value)} – ${formatDayOfYear(setting.rangeTo, locale.value)}`
</script>
