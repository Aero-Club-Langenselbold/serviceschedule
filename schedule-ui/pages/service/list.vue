<template>
  <AppPage :title="$t('service.list')" :description="$t('service.listDescription')" :error-message="errorMessage" :success-message="successMessage">
    <template #actions>
      <UButton to="/service/add" icon="i-lucide-plus" :label="$t('nav.service.add')" />
    </template>

    <UInput
      v-if="services.length > 1"
      v-model="search"
      icon="i-lucide-search"
      :placeholder="$t('service.search')"
      :aria-label="$t('service.search')"
      class="mb-4 w-full sm:max-w-xs"
    />

    <Spinner v-if="loading" />
    <p v-else-if="!filtered.length" class="rounded-xl border border-dashed border-default p-6 text-center text-sm text-muted">
      {{ services.length ? $t('service.noMatch') : $t('service.empty') }}
    </p>

    <ul v-else class="space-y-4">
      <li v-for="service in filtered" :key="service.id" class="rounded-xl border border-default bg-default p-4" data-service>
        <div class="flex flex-wrap items-start justify-between gap-3">
          <div class="min-w-0">
            <h2 class="text-lg font-semibold text-highlighted">{{ service.servicename }}</h2>
            <div class="mt-1 flex flex-wrap gap-2">
              <UBadge color="neutral" variant="subtle" icon="i-lucide-sliders-horizontal">
                {{ $t('service.settingCount', service.settings.length) }}
              </UBadge>
              <UBadge color="neutral" variant="subtle" icon="i-lucide-user-check" data-minimum-age>
                {{ $t('service.minimumAgeBadge', { age: service.minimumAge ?? DEFAULT_MINIMUM_AGE }) }}
              </UBadge>
              <UBadge v-if="service.addAtImport" color="primary" variant="subtle" icon="i-lucide-user-plus">
                {{ $t('service.addedAtImport') }}
              </UBadge>
            </div>
          </div>
          <div class="flex shrink-0 gap-2">
            <UButton :to="`/service/edit/${service.id}`" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('common.edit')" />
            <ConfirmationDialog
              variant="ghost" color="error" icon="i-lucide-trash" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('common.delete')" :modal-title="$t('service.deleteConfirm', { name: service.servicename })"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(service)"
            />
          </div>
        </div>

        <p v-if="!service.settings.length" class="mt-4 text-sm text-muted">{{ $t('service.noSettings') }}</p>
        <div v-else class="mt-4">
          <!-- column headings, below md every value carries its own label -->
          <div :class="gridClass" class="hidden border-b border-default pb-2 text-xs font-medium text-muted md:grid">
            <span>{{ $t('service.period') }}</span>
            <span class="flex justify-between" aria-hidden="true">
              <span v-for="month in monthItems" :key="month.value" class="w-0 flex-1 text-center">{{ month.short }}</span>
            </span>
            <span>{{ $t('service.days') }}</span>
            <span>{{ $t('service.time') }}</span>
            <span class="text-right">{{ $t('service.mandatoryAssignees') }}</span>
          </div>
          <ul class="divide-y divide-default">
            <li
              v-for="{ setting, overlapping } in rows(service)"
              :key="setting.id ?? `${setting.rangeFrom}-${setting.startTime}`"
              :class="gridClass"
              class="grid items-center gap-x-4 gap-y-2 py-3"
              data-setting
            >
              <div class="flex items-center gap-2">
                <UIcon v-if="overlapping" name="i-lucide-triangle-alert" class="size-4 shrink-0 text-warning" :aria-label="$t('service.overlapTitle')" />
                <span>
                  <span class="text-xs text-muted md:sr-only">{{ $t('service.period') }}: </span>
                  <span class="font-medium text-highlighted tabular-nums">{{ rangeLabel(setting) }}</span>
                  <span v-if="rangeWrapsYear(setting.rangeFrom, setting.rangeTo)" class="block text-xs text-muted">{{ $t('service.wrapsYear') }}</span>
                </span>
              </div>
              <ServiceYearTimeline :from="setting.rangeFrom" :to="setting.rangeTo" :label="rangeLabel(setting)" :highlight="overlapping" />
              <div class="flex flex-wrap gap-1.5">
                <span class="sr-only">{{ $t('service.days') }}: </span>
                <UBadge v-for="day in activeDays(setting)" :key="day" color="neutral" variant="soft" size="sm">{{ $t(`service.${day}`) }}</UBadge>
                <span v-if="!activeDays(setting).length" class="text-sm text-muted">{{ $t('service.noDays') }}</span>
              </div>
              <div class="flex items-center gap-1.5 text-sm tabular-nums">
                <UIcon name="i-lucide-clock" class="size-4 text-muted" aria-hidden="true" />
                <span class="sr-only">{{ $t('service.time') }}: </span>
                {{ formatServiceTime(setting.startTime) }} – {{ formatServiceTime(setting.endTime) }}
              </div>
              <div class="flex items-center gap-1.5 text-sm tabular-nums md:justify-end">
                <UIcon name="i-lucide-users" class="size-4 text-muted" aria-hidden="true" />
                {{ $t('service.assigneeCount', setting.mandatoryAssignees) }}
              </div>
            </li>
          </ul>
          <UAlert
            v-if="rows(service).some(row => row.overlapping)"
            class="mt-3"
            color="warning"
            variant="subtle"
            icon="i-lucide-triangle-alert"
            :title="$t('service.overlapTitle')"
            :description="$t('service.overlapDescription')"
          />
        </div>
      </li>
    </ul>
  </AppPage>
</template>

<script lang="ts" setup>
import type { Service } from '~/types/service'
import type { Settings } from '~/types/settings'

const { t, locale } = useI18n()

const services = ref<Service[]>([])
const loading = ref(true)
const search = ref('')
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const monthItems = useMonthItems()

const gridClass = 'md:grid-cols-[minmax(8rem,10rem)_minmax(10rem,1fr)_minmax(9rem,12rem)_7rem_6rem]'

const filtered = computed(() => {
  const term = search.value.trim().toLowerCase()
  return term ? services.value.filter(service => service.servicename.toLowerCase().includes(term)) : services.value
})

const rows = (service: Service) => {
  const sorted = sortSettings(service.settings)
  const overlaps = overlappingSettings(sorted)
  return sorted.map((setting, index) => ({ setting, overlapping: overlaps.has(index) }))
}

const activeDays = (setting: Settings) => SERVICE_DAY_TYPES.filter(day => setting[day])
const rangeLabel = (setting: Settings) => `${formatDayOfYear(setting.rangeFrom, locale.value)} – ${formatDayOfYear(setting.rangeTo, locale.value)}`

const fetchData = async () => {
  loading.value = true
  const { data, error } = await useAPI<Service[]>('/service/list', { method: 'GET' })
  loading.value = false
  if (error.value) {
    errorMessage.value = t('service.loadFailure')
  } else {
    services.value = data.value ?? []
  }
}

const remove = async (service: Service) => {
  errorMessage.value = null
  successMessage.value = null
  const { error } = await useAPI(`/service/delete/${service.id}`, { method: 'DELETE' })
  if (error.value) {
    errorMessage.value = t('service.deleteFailure')
    return
  }
  successMessage.value = t('service.deleteSuccess')
  await fetchData()
}

onMounted(fetchData)

definePageMeta({
  help: 'schedules/services',
  modules: ['SCHEDULE', 'WINCH'],
  middleware: ['authenticated', 'service-admin']
})
</script>
