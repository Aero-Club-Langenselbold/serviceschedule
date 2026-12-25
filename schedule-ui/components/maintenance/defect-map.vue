<template>
  <section class="space-y-3 rounded-xl border border-default bg-default p-4" data-defect-map>
    <div class="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
      <div>
        <h2 class="font-semibold text-highlighted">{{ $t('maintenance.schema.map.title') }} · {{ aircraft.registration }}</h2>
        <p class="text-sm text-muted">{{ $t('maintenance.schema.map.description') }}</p>
      </div>
      <USelect
        v-if="classificationItems.length > 1" v-model="classification" :items="classificationItems" class="w-full sm:w-60"
        :aria-label="$t('maintenance.classification.name')" data-map-classification
      />
    </div>
    <template v-if="aircraft.schema">
      <MaintenanceAircraftSchemaViews
        v-model:view="view" :schema="aircraft.schema" :pins="pins" :counts="counts" pins-interactive :name="aircraft.registration"
        @pin="emit('open', $event)"
      />
      <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted">
        <span v-for="priority in DEFECT_PRIORITIES" :key="priority" class="inline-flex items-center gap-1">
          <span class="size-2.5 rounded-full" :class="LEGEND[priorityColor(priority)]" />{{ priorityLabel(priority) }}
        </span>
      </div>
      <p v-if="!pins.length" class="text-sm text-muted" data-map-empty>{{ $t('maintenance.schema.map.empty') }}</p>
    </template>
    <p v-else class="text-sm text-muted">{{ $t('maintenance.schema.map.noSchema') }}</p>
    <p v-if="withoutLocation" class="text-sm text-muted" data-without-location>{{ $t('maintenance.schema.map.withoutLocation', withoutLocation) }}</p>
  </section>
</template>

<script lang="ts" setup>
import type { Aircraft, Defect, SchemaView } from '~/types/maintenance'
import { DEFECT_PRIORITIES } from '~/composables/useMaintenance'
import { SCHEMA_VIEWS } from '~/composables/useAircraftSchema'

/** Every open defect of an aircraft with a place on its drawing, coloured by priority; a pin opens its defect. */
const props = defineProps<{ aircraft: Aircraft, defects: Defect[] }>()
const emit = defineEmits<{ open: [id: string] }>()

const LEGEND: Record<string, string> = { error: 'bg-error', warning: 'bg-warning', info: 'bg-info' }
const ALL = 'all'
const NONE = 'none'

const { t } = useI18n()
const { isDefectOpen, priorityColor, priorityLabel } = useMaintenance()
const { defectPins } = useDefectLocations()

const view = ref<SchemaView>('TOP')
const classification = ref(ALL)

const open = computed(() => props.defects.filter(isDefectOpen))
const classificationItems = computed(() => {
  const names = new Map(open.value.filter(defect => defect.classification).map(defect => [defect.classification!.id, defect.classification!.name]))
  return [
    { label: t('maintenance.schema.map.allClassifications'), value: ALL },
    ...[...names].sort((a, b) => a[1].localeCompare(b[1])).map(([value, label]) => ({ label, value })),
    ...(open.value.some(defect => !defect.classification) && names.size ? [{ label: t('maintenance.schema.map.withoutClassification'), value: NONE }] : [])
  ]
})
const chosen = computed(() => open.value.filter(defect => classification.value === ALL
  || (classification.value === NONE ? !defect.classification : defect.classification?.id === classification.value)))
const pins = computed(() => defectPins(chosen.value, props.aircraft.schema))
const counts = computed(() => Object.fromEntries(SCHEMA_VIEWS.map(option => [option, pins.value.filter(pin => pin.location.view === option).length])))
const withoutLocation = computed(() => chosen.value.filter(defect => !defect.location).length)

// the view with the most pins first
watch(() => props.aircraft.id, () => {
  const best = SCHEMA_VIEWS.reduce((most, option) => ((counts.value[option] ?? 0) > (counts.value[most] ?? 0) ? option : most), 'TOP' as SchemaView)
  view.value = best
  classification.value = ALL
}, { immediate: true })
</script>
