<template>
  <section v-if="loaded" class="rounded-xl border bg-default p-4" :class="open.length ? 'border-warning/50' : 'border-default'" data-open-defects>
    <h2 class="flex items-center gap-2 font-semibold text-highlighted">
      <UIcon name="i-lucide-triangle-alert" class="size-4" :class="open.length ? 'text-warning' : 'text-muted'" />
      {{ $t('operations.openDefects.title') }}
      <UBadge v-if="open.length" color="warning" variant="subtle" size="sm" :label="String(open.length)" />
      <UButton
        v-if="open.some(defect => defect.location)" :to="{ path: '/maintenance/defects', query: { aircraft: aircraftId, show: 'map' } }"
        color="neutral" variant="link" size="xs" icon="i-lucide-map" :label="$t('maintenance.schema.map.open')" class="ml-auto" data-open-map
      />
    </h2>
    <p v-if="!open.length" class="mt-2 text-sm text-muted">{{ $t('operations.openDefects.none') }}</p>
    <ul v-else class="mt-2 divide-y divide-default">
      <li v-for="defect in open" :key="defect.id" :data-defect="defect.id">
        <NuxtLink :to="{ path: '/maintenance/defects', query: { aircraft: aircraftId, defect: defect.id } }" class="flex flex-wrap items-center gap-2 py-2 hover:text-primary">
          <span class="min-w-0 flex-1">
            <span class="block truncate font-medium">{{ defect.title }}</span>
            <span v-if="defect.location" class="flex items-center gap-1 text-xs text-muted" data-defect-location><UIcon name="i-lucide-map-pin" class="size-3 shrink-0" />{{ locationLabel(defect.location) }}</span>
            <span class="block text-xs text-muted">{{ $t('operations.openDefects.reported', { when: formatWhen(defect.reportedAt) }) }}</span>
          </span>
          <UBadge v-if="defect.classification" color="neutral" variant="subtle" size="sm" icon="i-lucide-tag" :label="defect.classification.name" />
          <UBadge :color="priorityColor(defect.priority)" variant="subtle" size="sm" :label="priorityLabel(defect.priority)" />
          <UBadge :color="defectStatusColor(defect)" variant="subtle" size="sm" :label="defectStatusLabel(defect)" />
        </NuxtLink>
      </li>
    </ul>
  </section>
</template>

<script lang="ts" setup>
import type { Defect } from '~/types/maintenance'

/**
 * The known open defects (open or in progress) of the aircraft of a checklist, highest priority first, so they are in
 * mind while checking it. Only with the module of the defect book; load() reads them again (after a report).
 */
const props = defineProps<{ aircraftId: string }>()

const { isDefectOpen, priorityColor, priorityLabel, defectStatusColor, defectStatusLabel, formatWhen } = useMaintenance()
const { uses } = useClubsStore()
const { locationLabel } = useAircraftSchema()

const defects = ref<Defect[]>([])
const loaded = ref(false)

const open = computed(() => defects.value.filter(isDefectOpen)
  .sort((a, b) => DEFECT_PRIORITIES.indexOf(a.priority) - DEFECT_PRIORITIES.indexOf(b.priority) || (b.reportedAt ?? '').localeCompare(a.reportedAt ?? '')))

const load = async () => {
  if (!uses('DEFECTS')) {
    return
  }
  const { data, error } = await useAPI<Defect[]>(`/maintenance/defects?aircraftId=${encodeURIComponent(props.aircraftId)}`, { method: 'GET' })
  if (!error.value) {
    defects.value = data.value ?? []
    loaded.value = true
  }
}

onMounted(load)
watch(() => props.aircraftId, load)
defineExpose({ load })
</script>
