<template>
  <section v-if="shown" class="space-y-2" data-defect-location>
    <div class="flex flex-wrap items-center justify-between gap-2">
      <h3 class="text-sm font-semibold text-highlighted">{{ $t('maintenance.schema.location.title') }}</h3>
      <div v-if="defect.locatable && schema && !editing" class="flex flex-wrap gap-1">
        <UButton
          color="neutral" variant="outline" size="sm" icon="i-lucide-map-pin"
          :label="defect.location ? $t('maintenance.schema.location.change') : $t('maintenance.schema.location.mark')" data-mark-location @click="startEditing"
        />
        <UButton
          v-if="defect.location" color="neutral" variant="ghost" size="sm" icon="i-lucide-x" :label="$t('maintenance.schema.location.remove')"
          :loading="busy" data-remove-location @click="send('/location', 'DELETE')"
        />
      </div>
    </div>

    <form v-if="editing && schema" class="space-y-2 rounded-lg border border-default p-3" data-location-form @submit.prevent="save">
      <MaintenanceDefectLocationPicker v-model="draft" :schema="schema" :name="name" />
      <div class="flex justify-end gap-2">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="editing = false" />
        <UButton type="submit" icon="i-lucide-check" :label="$t('common.save')" :loading="busy" :disabled="!draft" data-save-location />
      </div>
    </form>

    <template v-else-if="defect.location">
      <MaintenanceAircraftSchemaViews v-if="schema && placed" v-model:view="view" :schema="schema" :pins="pins" :name="name" fit />
      <p class="flex items-center gap-2 text-sm">
        <UIcon name="i-lucide-map-pin" class="size-4 shrink-0 text-primary" />
        <span class="font-medium text-highlighted" data-location-label>{{ locationLabel(defect.location, drawing) }}</span>
      </p>
      <p v-if="!schema" class="text-xs text-muted">{{ $t('maintenance.schema.location.noSchema') }}</p>
      <p v-else-if="!placed" class="text-xs text-muted">{{ $t('maintenance.schema.location.notDrawn') }}</p>
      <p v-else-if="placed.approximate" class="text-xs text-muted" data-location-approximate>{{ $t('maintenance.schema.location.approximate') }}</p>
    </template>
    <p v-else-if="schema" class="text-sm text-muted">{{ $t('maintenance.schema.location.none') }}</p>
    <p v-else class="text-sm text-muted">{{ $t('maintenance.schema.location.noSchemaAdmin') }}</p>
  </section>
</template>

<script lang="ts" setup>
import type { AircraftSchema, Defect, DefectLocation, SchemaPin, SchemaView } from '~/types/maintenance'
import { placeLocation, schemaDrawing } from '~/composables/useAircraftSchema'

/**
 * Where a defect is on the drawing of its aircraft, in the detail. Every member marks or changes it until the defect is signed
 * off (locatable); send stores it like every other change of the detail.
 */
const props = defineProps<{
  defect: Defect
  schema: AircraftSchema | null
  busy: boolean
  send: (path: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => Promise<boolean>
}>()

const { locationLabel } = useAircraftSchema()
const { canManageAircraft } = storeToRefs(useUserStore())

// only aircraft are drawn; without schema the section only names a place marked before, and tells aircraft administrators what to do
const shown = computed(() => props.defect.aircraftCategory === 'AIRCRAFT' && (!!props.schema || !!props.defect.location || canManageAircraft.value))
const name = computed(() => props.defect.aircraftLabel)
const drawing = computed(() => (props.schema ? schemaDrawing(props.schema) : null))
const placed = computed(() => (drawing.value && props.defect.location ? placeLocation(drawing.value, props.defect.location) : null))
const pins = computed<SchemaPin[]>(() => (props.defect.location
  ? [{ id: props.defect.id, location: props.defect.location, color: 'primary', label: locationLabel(props.defect.location, drawing.value) }]
  : []))

const view = ref<SchemaView>(props.defect.location?.view ?? 'TOP')
watch(() => props.defect.location?.view, (chosen) => {
  if (chosen) {
    view.value = chosen
  }
})

const editing = ref(false)
const draft = ref<DefectLocation | null>(null)
watch(() => props.defect.id, () => {
  editing.value = false
})

const startEditing = () => {
  draft.value = props.defect.location ?? null
  editing.value = true
}

const save = async () => {
  if (draft.value && await props.send('/location', 'PUT', draft.value)) {
    editing.value = false
  }
}
</script>
