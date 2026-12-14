<template>
  <UCard :ui="{ root: 'rounded-xl' }" data-club-export>
    <div class="space-y-4">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.clubExport.title') }}</h2>
          <HelpButton topic="settings/administration#export" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.clubExport.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="null" />
      <p v-if="loading" class="text-sm text-muted" role="status" data-export-running>{{ $t('settings.clubExport.running') }}</p>
      <UButton icon="i-lucide-download" :label="$t('settings.clubExport.button')" :loading="loading" data-export-button @click="download" />
    </div>
  </UCard>
</template>

<script lang="ts" setup>
/** Administrators take all data of their club along as a ZIP, e.g. before the club is disabled or deleted. */
const { t } = useI18n()
const { profile } = storeToRefs(useClubsStore())
const loading = ref(false)
const errorMessage = ref<string | null>(null)

const download = async () => {
  loading.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<Blob>('/tenant/current/export', { method: 'GET', responseType: 'blob' })
  loading.value = false
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 409 ? 'settings.clubExport.alreadyRunning' : 'settings.clubExport.error')
    return
  }
  const url = window.URL.createObjectURL(data.value)
  const link = document.createElement('a')
  link.href = url
  link.download = `${profile.value?.slug ?? 'export'}-${localDay()}.zip`
  link.click()
  window.URL.revokeObjectURL(url)
}
</script>
