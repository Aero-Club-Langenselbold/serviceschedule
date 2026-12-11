<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-xl" data-schedule-settings>
    <form class="space-y-5" @submit.prevent="onSubmit">
      <Messages :error-message="errorMessage" :success-message="successMessage" />
      <p class="text-sm text-muted">{{ $t('settings.holidayInfo') }}</p>
      <UFormField :label="$t('settings.country')">
        <USelect
          v-model="selectedCountryId" value-key="id" :items="availableCountries" class="w-full" data-country
          @update:model-value="fetchAvailableStates"
        />
      </UFormField>
      <UFormField v-if="availableStates.length > 0" :label="$t('settings.state')">
        <USelect v-model="selectedStateId" value-key="id" :items="availableStates" class="w-full" data-state />
      </UFormField>
      <template v-if="settings.length">
        <USeparator />
        <UFormField
          v-for="setting in settings" :key="setting.settingKey" :label="$t('settings.keys.' + setting.settingKey)"
          :help="HINTS[setting.settingKey] ? $t(HINTS[setting.settingKey]!) : undefined"
        >
          <UInput
            v-model="setting.settingValue" class="w-full" :data-setting="setting.settingKey"
            v-bind="INPUTS[setting.settingKey] ?? {}"
          />
        </UFormField>
      </template>
      <UButton block size="lg" :label="$t('settings.save')" type="submit" :loading="loading" data-save-schedule-settings />
    </form>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * Settings of the service plans for schedule administrators: country/state for the public holidays and the common
 * settings of the plans (minimum number of available days, the range of services per plan a service newly given to a
 * member starts with; an empty maximum = no limit).
 */
import type { Country } from '~/types/country'
import type { SelectedState } from '~/types/selectedState'
import type { State } from '~/types/state'

type Option = { id: string, label: string }
type CommonSetting = { settingKey: string, settingValue: string | number | null }

const HINTS: Record<string, string> = {
  min_participation_count: 'settings.minParticipationHint',
  default_min_assignments: 'settings.defaultMinAssignmentsHint',
  default_max_assignments: 'settings.defaultMaxAssignmentsHint'
}
const RANGE_INPUT = { type: 'number', min: 0, max: 99, inputmode: 'numeric' }
const INPUTS: Record<string, Record<string, unknown>> = {
  min_participation_count: { type: 'number', min: 0, max: 999, inputmode: 'numeric' },
  default_min_assignments: RANGE_INPUT,
  default_max_assignments: { ...RANGE_INPUT, placeholder: '∞' }
}

const { t } = useI18n()
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const loading = ref(false)

const selectedCountryId = ref<string | undefined>(undefined)
const selectedStateId = ref<string | undefined>(undefined)
const availableCountries = ref<Option[]>([])
const availableStates = ref<Option[]>([])
const settings = ref<CommonSetting[]>([])

const fetchAvailableCountries = async () => {
  const { data, error } = await useAPI<Country[]>('/settings/countries', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  availableCountries.value = (data.value ?? []).map(country => ({ id: country.id, label: t('settings.countries.' + country.name.toLowerCase()) }))
}

const fetchAvailableStates = async (countryId: string) => {
  const { data, error } = await useAPI<State[]>(`/settings/states/${countryId}`, { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  availableStates.value = (data.value ?? []).map(state => ({
    id: state.id,
    label: t('settings.states.' + state.name.toLowerCase().replace('-', '').replace(' ', ''))
  }))
}

const fetchData = async () => {
  await fetchAvailableCountries()
  const [selected, scheduleSettings] = await Promise.all([
    useAPI<SelectedState>('/settings/selected-state', { method: 'GET' }),
    useAPI<CommonSetting[]>('/settings/schedule', { method: 'GET' })
  ])
  if (selected.error.value || scheduleSettings.error.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  const state = selected.data.value
  if (state?.country?.id) {
    selectedCountryId.value = state.country.id
    await fetchAvailableStates(state.country.id)
  }
  selectedStateId.value = state?.state?.id
  settings.value = scheduleSettings.data.value ?? []
}

const settingValue = (key: string) => settings.value.find(setting => setting.settingKey === key)?.settingValue

/** The default range of services per plan like the backend checks it: 0–99, no maximum = no limit, min ≤ max. */
const serviceRangeValid = () => {
  if (!settings.value.some(setting => setting.settingKey === 'default_min_assignments')) {
    return true
  }
  return serviceRangeError(parseRangeInput(settingValue('default_min_assignments')), parseRangeInput(settingValue('default_max_assignments'))) === null
}

const onSubmit = async () => {
  errorMessage.value = null
  successMessage.value = null
  if (!serviceRangeValid()) {
    errorMessage.value = t('settings.invalidServiceRange')
    return
  }
  loading.value = true
  try {
    if (settings.value.length) {
      const { data, error } = await useAPI<CommonSetting[]>('/settings/schedule', {
        method: 'PUT',
        body: settings.value.map(({ settingKey, settingValue }) => ({ settingKey, settingValue: settingValue == null ? '' : String(settingValue) }))
      })
      if (error.value) {
        errorMessage.value = error.value.statusCode === 400 ? t('settings.invalidValue') : t('settings.error')
        return
      }
      settings.value = data.value ?? settings.value
    }
    if (selectedCountryId.value && selectedStateId.value) {
      const { error } = await useAPI('/settings/selected-state', {
        method: 'POST', body: { country: { id: selectedCountryId.value }, state: { id: selectedStateId.value } }
      })
      if (error.value) {
        errorMessage.value = t('settings.error')
        return
      }
    }
    successMessage.value = t('settings.success')
  } finally {
    loading.value = false
  }
}

onMounted(fetchData)
</script>
