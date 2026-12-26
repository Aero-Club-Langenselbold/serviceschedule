<template>
  <div class="space-y-2" data-schema-views>
    <div class="flex flex-wrap items-center justify-between gap-2">
      <div class="flex flex-wrap gap-1" role="group" :aria-label="$t('maintenance.schema.preview')">
        <UButton
          v-for="option in SCHEMA_VIEWS" :key="option" size="sm" color="neutral"
          :variant="view === option ? 'solid' : 'outline'" :aria-pressed="view === option" :data-view-button="option"
          @click="view = option"
        >
          {{ viewLabel(option) }}
          <UBadge v-if="counts && counts[option]" color="neutral" :variant="view === option ? 'solid' : 'subtle'" size="sm" class="ml-0.5">{{ counts[option] }}</UBadge>
        </UButton>
      </div>
      <div class="flex gap-1">
        <UButton size="sm" color="neutral" variant="ghost" icon="i-lucide-zoom-out" :aria-label="$t('maintenance.schema.zoomOut')" :disabled="zoom <= 1" data-zoom-out @click="zoom--" />
        <UButton size="sm" color="neutral" variant="ghost" icon="i-lucide-zoom-in" :aria-label="$t('maintenance.schema.zoomIn')" :disabled="zoom >= MAX_ZOOM" data-zoom-in @click="zoom++" />
      </div>
    </div>
    <div class="overflow-auto rounded-lg border border-default bg-muted p-2" :class="frameClass">
      <div :style="{ width: `${zoom * 100}%` }" class="mx-auto">
        <MaintenanceAircraftSchema
          :schema="schema" :view="view" :pins="pins" :selectable="selectable" :pins-interactive="pinsInteractive"
          :active-zone="activeZone" :name="name" :style="fit ? { maxHeight: `calc(max(28rem, 100dvh - 20rem) * ${zoom})` } : undefined" @pick="emit('pick', $event)" @pin="emit('pin', $event)"
        />
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { AircraftSchema, DefectLocation, DefectZone, SchemaPin, SchemaView } from '~/types/maintenance'
import { SCHEMA_VIEWS } from '~/composables/useAircraftSchema'

/** The four views of the drawing of an aircraft to switch between, zoomable (on a tablet the parts are small). */
withDefaults(defineProps<{
  schema: AircraftSchema
  pins?: SchemaPin[]
  selectable?: boolean
  pinsInteractive?: boolean
  activeZone?: DefectZone | null
  /** Pins per view, shown on the buttons. */
  counts?: Partial<Record<SchemaView, number>> | null
  name?: string
  frameClass?: string
  /** In a dialog: not higher than the window, so the whole drawing shows without scrolling. */
  fit?: boolean
}>(), { pins: () => [], selectable: false, pinsInteractive: false, activeZone: null, counts: null, name: '', frameClass: '', fit: false })
const emit = defineEmits<{ pick: [location: DefectLocation], pin: [id: string] }>()
const view = defineModel<SchemaView>('view', { default: 'TOP' })

const MAX_ZOOM = 4
const { viewLabel } = useAircraftSchema()
const zoom = ref(1)
</script>
