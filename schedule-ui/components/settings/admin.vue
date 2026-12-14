<template>
  <UCard v-if="shown.length || errorMessage" :ui="{ root: 'rounded-xl' }" class="max-w-xl" data-admin-settings>
    <form class="space-y-5" @submit.prevent="onSubmit">
      <div class="flex items-center gap-1">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.commonTitle') }}</h2>
        <HelpButton topic="settings/administration#common" />
      </div>
      <Messages :error-message="errorMessage" :success-message="successMessage" />
      <UFormField v-for="setting in shown" :key="setting.settingKey" :label="$t('settings.keys.' + setting.settingKey)">
        <UInput v-model="setting.settingValue" class="w-full" :data-setting="setting.settingKey" />
      </UFormField>
      <UButton v-if="shown.length" block size="lg" :label="$t('settings.save')" type="submit" :loading="loading" />
    </form>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * Further settings of the club for administrators (the password of the alarm system): the common settings except the
 * ones of the service plans, which are in the tab of the schedule administration. Nothing without any.
 */
type CommonSetting = { id: string, version: number, settingKey: string, settingValue: string | null }

const { t } = useI18n()
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const loading = ref(false)
const data = ref<CommonSetting[]>([])
// the password of the alarm system only where the club uses it
const { uses } = useClubsStore()
const shown = computed(() => data.value.filter(setting => setting.settingKey !== 'alarm_password' || uses('ALARM')))

const fetchData = async () => {
  const { data: settings, error } = await useAPI<CommonSetting[]>('/settings/common-settings', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  data.value = settings.value ?? []
}

const onSubmit = async () => {
  errorMessage.value = null
  successMessage.value = null
  loading.value = true
  const { data: saved, error } = await useAPI<CommonSetting[]>('/settings/common-settings', { method: 'POST', body: data.value })
  loading.value = false
  if (error.value) {
    errorMessage.value = t('settings.error')
    return
  }
  data.value = saved.value ?? data.value
  successMessage.value = t('settings.success')
}

onMounted(fetchData)
</script>
