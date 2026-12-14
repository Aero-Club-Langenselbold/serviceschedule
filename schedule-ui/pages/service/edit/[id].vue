<template>
  <AppPage
    :title="loaded ? $t('service.editTitle', { name: loaded.servicename }) : $t('service.edit')"
    back="/service/list"
    :back-label="$t('nav.service.list')"
    width="md"
    :error-message="errorMessage"
  >
    <Spinner v-if="loading" />
    <ServiceForm v-else-if="service" v-model="service" :saving="saving" cancel-to="/service/list" @submit="onSubmit" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Service } from '~/types/service'

const { t } = useI18n()
const route = useRoute()
const toast = useToast()

const id = computed(() => String(route.params.id))
const loaded = ref<Service | null>(null)
const service = ref<Service | null>(null)
const loading = ref(true)
const saving = ref(false)
const errorMessage = ref<string | null>(null)

const normalize = (value: Service): Service => ({
  ...value,
  minimumAge: value.minimumAge ?? DEFAULT_MINIMUM_AGE,
  settings: sortSettings(value.settings).map(setting => ({
    ...setting,
    startTime: formatServiceTime(setting.startTime),
    endTime: formatServiceTime(setting.endTime)
  }))
})

const load = async () => {
  loading.value = true
  const { data, error } = await useAPI<Service>(`/service/fetch/${id.value}`, { method: 'GET' })
  loading.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('service.loadFailure')
    return
  }
  loaded.value = data.value
  service.value = normalize(data.value)
}

const onSubmit = async () => {
  if (!service.value) return
  errorMessage.value = null
  saving.value = true
  const { error } = await useAPI('/service/save', { method: 'POST', body: service.value })
  saving.value = false
  if (error.value) {
    errorMessage.value = error.value.statusCode === 409 ? t('service.exists') : t('service.updateFailure')
    return
  }
  toast.add({ title: t('service.updateSuccess'), icon: 'i-lucide-circle-check', color: 'success' })
  await navigateTo('/service/list')
}

onMounted(load)

definePageMeta({
  help: 'schedules/services',
  modules: ['SCHEDULE', 'WINCH'],
  middleware: ['authenticated', 'service-admin']
})
</script>
