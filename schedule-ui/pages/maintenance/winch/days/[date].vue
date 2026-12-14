<template>
  <AppPage
    :title="$t('winch.dayTitle', { date: formatDay(date) })" :error-message="errorMessage" width="lg"
    :back="backPath" :back-label="day?.winch ? $t('winch.logbook') : $t('winch.title')"
  >
    <template v-if="day" #actions>
      <UButton
        v-if="day.logbookEntryId && day.winch && uses('LOGBOOK')" :to="`/maintenance/logbook?aircraft=${day.winch.id}&entry=${day.logbookEntryId}`" color="neutral"
        variant="outline" icon="i-lucide-notebook-pen" :label="$t('winch.logbookEntry')" data-logbook-entry
      />
      <UButton v-if="day.today" to="/maintenance/winch" icon="i-lucide-pencil" :label="$t('winch.openToday')" />
    </template>

    <MaintenanceWinchDay v-if="day" :detail="day" @update="day = $event" @reload="load" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { WinchDay } from '~/types/winch'

const { uses } = useClubsStore()

/**
 * A page of the winch book, read only; winch book administrators correct remarks and delete entries. Opened from the
 * entry of the day in the logbook of the winch, which lists the earlier days.
 */
const route = useRoute()
const { t } = useI18n()
const { formatDay } = useMaintenance()

const date = computed(() => String(route.params.date ?? ''))
const day = ref<WinchDay | null>(null)
const errorMessage = ref<string | null>(null)
const backPath = computed(() => day.value?.winch ? `/maintenance/logbook?aircraft=${day.value.winch.id}` : '/maintenance/winch')

const load = async () => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date.value)) {
    errorMessage.value = t('winch.notFound')
    return
  }
  const { data, error } = await useAPI<WinchDay>(`/maintenance/winch/days/${date.value}`, { method: 'GET' })
  if (error.value) {
    errorMessage.value = error.value.statusCode === 404 ? t('winch.notFound') : t('winch.loadError')
    day.value = null
    return
  }
  errorMessage.value = null
  day.value = data.value as WinchDay
}

watch(date, load)
onMounted(load)

definePageMeta({
  help: 'operations/winch',
  modules: ['WINCH'],
  middleware: ['authenticated', 'winch-book']
})
</script>
