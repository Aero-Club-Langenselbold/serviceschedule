<template>
  <AppPage
    :title="$t('service.add')"
    back="/service/list"
    :back-label="$t('nav.service.list')"
    width="md"
    :error-message="errorMessage"
    :success-message="successMessage"
  >
    <ServiceForm v-model="service" :saving="saving" cancel-to="/service/list" @submit="onSubmit" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Service } from '~/types/service'

const { t } = useI18n()

const newService = (): Service => ({ id: '', servicename: '', addAtImport: false, minimumAge: DEFAULT_MINIMUM_AGE, settings: [emptySetting()] })

const service = ref<Service>(newService())
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const onSubmit = async () => {
  errorMessage.value = null
  successMessage.value = null
  saving.value = true
  const { error } = await useAPI('/service/save', { method: 'POST', body: service.value })
  saving.value = false
  if (error.value?.statusCode === 409) {
    errorMessage.value = t('service.exists')
  } else if (error.value) {
    errorMessage.value = t('service.error')
  } else {
    successMessage.value = t('service.success')
    service.value = newService()
  }
}

definePageMeta({
  help: 'schedules/services',
  modules: ['SCHEDULE', 'WINCH'],
  middleware: ['authenticated', 'service-admin']
})
</script>
