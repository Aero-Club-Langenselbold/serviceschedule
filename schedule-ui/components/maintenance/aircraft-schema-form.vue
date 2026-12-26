<template>
  <fieldset class="space-y-3" data-aircraft-schema>
    <legend class="text-sm font-medium text-highlighted">{{ $t('maintenance.schema.title') }}</legend>
    <p class="text-xs text-muted">{{ $t('maintenance.schema.hint') }}</p>
    <p v-if="!current.schema" class="text-sm text-muted" data-no-schema>{{ $t('maintenance.schema.none') }}</p>

    <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-1">
      <UFormField :label="$t('maintenance.schema.preset')">
        <USelect
          :model-value="undefined" :items="presetItems" :placeholder="$t('maintenance.schema.presetPlaceholder')" class="w-full"
          data-schema-preset @update:model-value="usePreset"
        />
      </UFormField>
      <UFormField v-if="copyable.length" :label="$t('maintenance.schema.copyFrom')">
        <USelect
          :model-value="undefined" :items="copyItems" :placeholder="$t('maintenance.schema.copyFromPlaceholder')" class="w-full"
          data-schema-copy @update:model-value="copyFrom"
        />
      </UFormField>
    </div>

    <div class="grid gap-3 sm:grid-cols-2 lg:max-xl:grid-cols-3 xl:grid-cols-1">
      <UFormField v-for="field in SELECT_FIELDS" :key="field" :label="$t(`maintenance.schema.fields.${field}`)">
        <USelect v-model="draft[field]" :items="itemsOf(field)" class="w-full" :data-schema-field="field" />
      </UFormField>
    </div>
    <div class="grid gap-2 sm:grid-cols-2 lg:max-xl:grid-cols-4 xl:grid-cols-1">
      <USwitch v-for="field in SWITCH_FIELDS" :key="field" v-model="draft[field]" :label="$t(`maintenance.schema.fields.${field}`)" :data-schema-switch="field" />
    </div>

    <Teleport :to="preview" :disabled="!preview">
      <MaintenanceAircraftSchemaViews v-model:view="view" :schema="draft" :name="current.registration" fit />
    </Teleport>
    <p class="text-xs text-muted">{{ $t('maintenance.schema.keptLocations') }}</p>

    <div class="flex flex-wrap justify-end gap-2">
      <UButton
        v-if="current.schema" color="error" variant="ghost" size="sm" icon="i-lucide-trash-2" :label="$t('maintenance.schema.delete')"
        :disabled="busy" data-delete-schema @click="remove"
      />
      <UButton size="sm" icon="i-lucide-check" :label="$t('maintenance.schema.save')" :loading="busy" :disabled="!changed" data-save-schema @click="save" />
    </div>
  </fieldset>
</template>

<script lang="ts" setup>
import type { Aircraft, AircraftSchema, SchemaView } from '~/types/maintenance'
import {
  SCHEMA_ENGINES, SCHEMA_LANDING_GEARS, SCHEMA_PRESET_KEYS, SCHEMA_PRESETS, SCHEMA_SEATS, SCHEMA_TAILS, SCHEMA_WING_POSITIONS, SCHEMA_WING_SPANS
} from '~/composables/useAircraftSchema'

type SelectField = 'engine' | 'tail' | 'wingPosition' | 'wingSpan' | 'seats' | 'landingGear'
type SwitchField = 'winglets' | 'flaps' | 'airbrakes' | 'wingStruts'
const SELECT_FIELDS: SelectField[] = ['engine', 'tail', 'wingPosition', 'wingSpan', 'seats', 'landingGear']
const SWITCH_FIELDS: SwitchField[] = ['winglets', 'flaps', 'airbrakes', 'wingStruts']
const OPTIONS: Record<SelectField, readonly string[]> = {
  engine: SCHEMA_ENGINES, tail: SCHEMA_TAILS, wingPosition: SCHEMA_WING_POSITIONS, wingSpan: SCHEMA_WING_SPANS, seats: SCHEMA_SEATS, landingGear: SCHEMA_LANDING_GEARS
}

/**
 * The schema of a saved aircraft, on which defects are marked: a few properties (or a starting point, or the schema of another
 * aircraft), with a preview (in the element preview if there is one). Stored at once with its own button, apart from the form around it, and reported with the aircraft.
 */
const props = defineProps<{ aircraft: Aircraft, preview?: HTMLElement | null }>()
const emit = defineEmits<{ changed: [aircraft: Aircraft] }>()

const { t } = useI18n()
const toast = useToast()

const current = ref<Aircraft>(props.aircraft)
const draft = ref<AircraftSchema>({ ...(props.aircraft.schema ?? SCHEMA_PRESETS.gliderSingle!) })
watch(() => props.aircraft, (aircraft) => {
  current.value = aircraft
  draft.value = { ...(aircraft.schema ?? SCHEMA_PRESETS.gliderSingle!) }
})
const view = ref<SchemaView>('TOP')
const busy = ref(false)
const others = ref<Aircraft[]>([])

const changed = computed(() => {
  const saved = current.value.schema
  return !saved || [...SELECT_FIELDS, ...SWITCH_FIELDS].some(field => draft.value[field] !== saved[field])
})
const itemsOf = (field: SelectField) => OPTIONS[field].map(value => ({ label: t(`maintenance.schema.options.${field}.${value}`), value }))
const presetItems = computed(() => SCHEMA_PRESET_KEYS.map(key => ({ label: t(`maintenance.schema.presets.${key}`), value: key })))
const copyable = computed(() => others.value.filter(other => other.id !== current.value.id && other.category === 'AIRCRAFT' && other.schema))
const copyItems = computed(() => copyable.value.map(other => ({ label: `${other.registration} · ${other.type}`, value: other.id })))

const usePreset = (key: string) => {
  const preset = SCHEMA_PRESETS[key]
  if (preset) {
    draft.value = { ...preset }
  }
}

const copyFrom = (id: string) => {
  const schema = copyable.value.find(other => other.id === id)?.schema
  if (schema) {
    draft.value = { ...schema }
    toast.add({ title: t('maintenance.schema.copied'), icon: 'i-lucide-info', color: 'info' })
  }
}

onMounted(async () => {
  const { data } = await useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  others.value = data.value ?? []
})

const stored = (aircraft: Aircraft, message: string) => {
  current.value = aircraft
  draft.value = { ...(aircraft.schema ?? draft.value) }
  toast.add({ title: t(message), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('changed', aircraft)
}

const save = async () => {
  busy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/schema`, { method: 'PUT', body: draft.value })
  busy.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.schema.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  stored(data.value as Aircraft, 'maintenance.schema.saved')
}

const remove = async () => {
  busy.value = true
  const { data, error } = await useAPI<Aircraft>(`/maintenance/aircraft/${current.value.id}/schema`, { method: 'DELETE' })
  busy.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.schema.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  stored(data.value as Aircraft, 'maintenance.schema.deleted')
}
</script>
