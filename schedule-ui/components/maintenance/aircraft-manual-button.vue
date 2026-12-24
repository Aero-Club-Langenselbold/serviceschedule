<template>
  <UButton
    v-if="manual?.url" :to="manual.url" target="_blank" rel="noopener noreferrer" external color="neutral" variant="outline" size="sm"
    icon="i-lucide-book-open" :label="label" :aria-label="$t('maintenance.media.openManual', { label })" data-manual-link
  />
  <UButton
    v-else-if="manual" color="neutral" variant="outline" size="sm" icon="i-lucide-book-open" :label="label"
    :aria-label="$t('maintenance.media.openManual', { label })" data-manual-file @click="openManual(aircraftId, manual.fileName)"
  />
</template>

<script lang="ts" setup>
import type { AircraftManual, EquipmentCategory } from '~/types/maintenance'

/** Opens the manual of an aircraft: a link in a new tab, an uploaded PDF loaded with the token. Nothing without manual. */
const props = defineProps<{ aircraftId: string, category: EquipmentCategory | null | undefined, manual: AircraftManual | null | undefined }>()

const { manualLabel, openManual } = useAircraftMedia()
const label = computed(() => manualLabel(props.category))
</script>
