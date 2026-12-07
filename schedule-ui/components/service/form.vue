<template>
  <form class="space-y-6" novalidate @submit.prevent="submit">
    <section class="space-y-4 rounded-xl border border-default bg-default p-4 sm:p-5">
      <UFormField :label="$t('service.name')">
        <UInput v-model="service.servicename" type="text" class="w-full" />
      </UFormField>
      <UFormField :label="$t('service.minimumAge')" :description="$t('service.minimumAgeHint')">
        <UInputNumber v-model="service.minimumAge" :min="0" :max="99" class="w-32" data-minimum-age />
      </UFormField>
      <UCheckbox v-model="service.addAtImport" :label="$t('service.addAtImport')" :description="$t('service.addAtImportHint')" />
    </section>

    <section class="space-y-3">
      <div>
        <h2 class="text-base font-semibold text-highlighted">{{ $t('service.settings') }}</h2>
        <p class="text-sm text-muted">{{ $t('service.settingsHint') }}</p>
      </div>
      <p v-if="!service.settings.length" class="rounded-lg border border-dashed border-default p-4 text-sm text-muted">
        {{ $t('service.noSettings') }}
      </p>
      <ServiceSettingsEditor :settings="service.settings" @remove="service.settings.splice($event, 1)" />
      <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('service.addSetting')" @click="service.settings.push(emptySetting())" />
    </section>

    <UAlert v-if="invalid" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="invalid" />

    <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
      <UButton v-if="cancelTo" :to="cancelTo" color="neutral" variant="outline" :label="$t('common.cancel')" class="justify-center" />
      <UButton type="submit" size="lg" icon="i-lucide-save" :label="$t('service.save')" :loading="saving" class="justify-center" />
    </div>
  </form>
</template>

<script lang="ts" setup>
import type { Service } from '~/types/service'

// Name, minimum age, import flag and any number of settings of a service; used to create and to edit one.
const service = defineModel<Service>({ required: true })
defineProps<{ saving?: boolean, cancelTo?: string }>()
const emit = defineEmits<{ submit: [] }>()

const { t } = useI18n()
const invalid = ref<string | null>(null)
const MIN_AGE = 0
const MAX_AGE = 99

const validate = () => {
  if (!service.value.servicename?.trim()) return t('service.nameRequired')
  const age = service.value.minimumAge
  if (!Number.isInteger(age) || age < MIN_AGE || age > MAX_AGE) return t('service.minimumAgeInvalid')
  const incomplete = service.value.settings.findIndex(setting =>
    !isDayOfYear(setting.rangeFrom) || !isDayOfYear(setting.rangeTo) || !setting.startTime || !setting.endTime)
  if (incomplete >= 0) return t('service.settingIncomplete', { number: incomplete + 1 })
  return null
}

const submit = () => {
  invalid.value = validate()
  if (!invalid.value) emit('submit')
}
</script>
