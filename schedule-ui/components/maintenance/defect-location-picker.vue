<template>
  <div class="space-y-2" data-location-picker>
    <p class="text-xs text-muted">{{ $t('maintenance.schema.location.pickHint') }}</p>
    <MaintenanceAircraftSchemaViews
      v-model:view="view" :schema="schema" :pins="pins" selectable fit :active-zone="location?.zone ?? null" :name="name"
      @pick="location = $event"
    />
    <div class="flex flex-wrap items-center gap-2 text-sm">
      <template v-if="location">
        <UIcon name="i-lucide-map-pin" class="size-4 shrink-0 text-primary" />
        <span class="min-w-0 flex-1 font-medium text-highlighted" data-location-label>{{ locationLabel(location, drawing) }}</span>
        <UButton color="neutral" variant="ghost" size="sm" icon="i-lucide-x" :label="$t('maintenance.schema.location.remove')" data-remove-location @click="location = null" />
      </template>
      <span v-else class="text-muted">{{ $t('maintenance.schema.location.none') }}</span>
    </div>
    <p v-if="others.length" class="text-xs text-muted">{{ $t('maintenance.schema.location.others') }}</p>
  </div>
</template>

<script lang="ts" setup>
import type { AircraftSchema, DefectLocation, SchemaPin, SchemaView } from '~/types/maintenance'
import { schemaDrawing } from '~/composables/useAircraftSchema'

/** Marks where a defect is on the drawing of its aircraft; others: the other open defects, so nobody marks the same place twice. */
const props = withDefaults(defineProps<{ schema: AircraftSchema, others?: SchemaPin[], name?: string }>(), { others: () => [], name: '' })
const location = defineModel<DefectLocation | null>({ default: null })

const { locationLabel } = useAircraftSchema()
const view = ref<SchemaView>(location.value?.view ?? 'TOP')
watch(() => location.value?.view, (chosen) => {
  if (chosen) {
    view.value = chosen
  }
})

const drawing = computed(() => schemaDrawing(props.schema))
const pins = computed<SchemaPin[]>(() => [
  ...props.others.map(pin => ({ ...pin, color: 'neutral' as const })),
  ...(location.value ? [{ id: 'chosen', location: location.value, color: 'primary' as const, label: locationLabel(location.value, drawing.value) }] : [])
])
</script>
