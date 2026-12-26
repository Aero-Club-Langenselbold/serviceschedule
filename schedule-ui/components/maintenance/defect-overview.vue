<template>
  <section class="space-y-4 rounded-xl border border-default bg-default p-4" :data-overview="aircraft.id">
    <div class="flex flex-wrap items-center gap-2">
      <h2 class="font-semibold text-highlighted">{{ aircraft.registration }} <span class="font-normal text-muted">· {{ aircraft.type }}</span></h2>
      <UBadge :color="open.length ? 'warning' : 'success'" variant="subtle" data-open-count>{{ $t('maintenance.openDefects', open.length) }}</UBadge>
      <div class="flex flex-wrap gap-1 sm:ms-auto">
        <UButton
          color="neutral" variant="outline" size="sm" icon="i-lucide-triangle-alert" :label="$t('maintenance.schema.overview.defectBook')"
          :to="`/maintenance/defects?aircraft=${aircraft.id}`"
        />
        <UButton color="neutral" variant="ghost" size="sm" icon="i-lucide-pencil" :aria-label="$t('maintenance.aircraft.edit')" data-edit-aircraft @click="emit('edit')" />
      </div>
    </div>

    <!-- every view at once, so no defect hides behind a view that is not shown -->
    <div v-if="aircraft.schema" class="grid gap-3 md:grid-cols-2">
      <figure v-for="view in SCHEMA_VIEWS" :key="view" class="flex flex-col gap-2 rounded-lg border border-default bg-muted p-2">
        <figcaption class="flex items-center gap-1.5 text-xs font-medium text-muted">
          {{ viewLabel(view) }}
          <UBadge v-if="countOf(view)" color="neutral" variant="subtle" size="sm">{{ countOf(view) }}</UBadge>
        </figcaption>
        <MaintenanceAircraftSchema
          class="my-auto" :schema="aircraft.schema" :view="view" :pins="pins" pins-interactive :pin-scale="1.5" :name="aircraft.registration"
          @pin="emit('open', $event)"
        />
      </figure>
    </div>
    <div v-else class="flex flex-wrap items-center gap-3 rounded-lg border border-dashed border-default p-3 text-sm text-muted" data-no-schema>
      <span class="flex-1">{{ $t('maintenance.schema.map.noSchema') }}</span>
      <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('maintenance.schema.overview.createSchema')" data-create-schema @click="emit('edit')" />
    </div>

    <div v-if="unplaced.length" class="space-y-2" data-unplaced>
      <h3 class="text-sm font-medium text-highlighted">{{ $t('maintenance.schema.overview.unplaced') }}</h3>
      <ul class="flex flex-wrap gap-2">
        <li v-for="defect in unplaced" :key="defect.id" class="max-w-full">
          <UButton
            :color="priorityColor(defect.priority)" variant="subtle" size="sm" :label="defect.title" class="max-w-full"
            :data-unplaced-defect="defect.id" @click="emit('open', defect.id)"
          />
        </li>
      </ul>
    </div>
  </section>
</template>

<script lang="ts" setup>
import type { Aircraft, Defect, SchemaView } from '~/types/maintenance'
import { SCHEMA_VIEWS, placeLocation, schemaDrawing } from '~/composables/useAircraftSchema'

/** All open defects of one aircraft on the four views of its drawing; the ones that cannot be drawn are listed below. */
const props = defineProps<{ aircraft: Aircraft, defects: Defect[] }>()
const emit = defineEmits<{ open: [id: string], edit: [] }>()

const { isDefectOpen, priorityColor } = useMaintenance()
const { viewLabel } = useAircraftSchema()
const { defectPins } = useDefectLocations()

const open = computed(() => props.defects.filter(defect => defect.aircraftId === props.aircraft.id && isDefectOpen(defect)))
// also a place marked before on a part the schema does not show any more
const unplaced = computed(() => {
  const drawings = props.aircraft.schema ? schemaDrawing(props.aircraft.schema) : null
  return open.value.filter(defect => !drawings || !defect.location || !placeLocation(drawings, defect.location))
})
const pins = computed(() => defectPins(open.value.filter(defect => !unplaced.value.includes(defect)), props.aircraft.schema))
const countOf = (view: SchemaView) => pins.value.filter(pin => pin.location.view === view).length
</script>
