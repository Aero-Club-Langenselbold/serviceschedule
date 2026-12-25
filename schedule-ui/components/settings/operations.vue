<template>
  <div class="space-y-6" data-operations-settings>
    <p v-if="errorMessage" class="text-sm text-error">{{ errorMessage }}</p>
    <section v-if="roles" v-show="shows('roles')" class="rounded-xl border border-default bg-default p-4" data-operations-roles>
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.operations.roles') }}</h2>
      <p class="mt-1 text-sm text-muted">{{ $t('settings.operations.rolesHint') }}</p>
      <form class="mt-4 space-y-4" @submit.prevent="saveRoles">
        <UFormField :label="$t('settings.operations.flightDirectors')" :help="$t('settings.operations.flightDirectorsHint')">
          <USelectMenu
            v-model="directorIds" :items="serviceItems" value-key="value" multiple class="w-full sm:max-w-md"
            :placeholder="$t('settings.operations.noService')" data-flight-director-services
          />
        </UFormField>
        <UFormField :label="$t('settings.operations.flightInstructors')" :help="$t('settings.operations.flightInstructorsHint')">
          <USelectMenu
            v-model="instructorIds" :items="serviceItems" value-key="value" multiple class="w-full sm:max-w-md"
            :placeholder="$t('settings.operations.noService')" data-flight-instructor-services
          />
        </UFormField>
        <p v-if="!roles.services.length" class="text-sm text-muted">{{ $t('settings.operations.noServices') }}</p>
        <div class="flex justify-end">
          <UButton type="submit" :label="$t('common.save')" :loading="saving" data-save-operations-roles />
        </div>
      </form>
    </section>
    <template v-if="settings">
      <div v-show="shows('directions')" class="space-y-6">
        <SettingsOperationsList
          name="directions" :title="$t('settings.operations.directions')" :hint="$t('settings.operations.directionsHint')"
          help="operations/operations-settings#directions" :empty="$t('settings.operations.noDirections')" :add-label="$t('settings.operations.addDirection')"
          :fields="[{ key: 'name', label: $t('settings.operations.direction'), max: 20 }]" :items="settings.directions" unique :saving="saving"
          @save="items => saveList('directions', 'directions', items)"
        />
        <SettingsOperationsList
          name="sectors" :title="$t('settings.operations.sectors')" :hint="$t('settings.operations.sectorsHint')"
          help="operations/operations-settings#sectors" :empty="$t('settings.operations.noSectors')" :add-label="$t('settings.operations.addSector')"
          :fields="[{ key: 'name', label: $t('settings.operations.sector'), max: 100 }, { key: 'description', label: $t('settings.operations.sectorDescription'), max: 500, wide: true }]"
          :items="settings.sectors" unique :saving="saving" @save="items => saveList('sectors', 'sectors', items)"
        />
      </div>
      <SettingsOperationsList
        v-show="shows('contacts')"
        name="contacts" :title="$t('settings.operations.contacts')" :hint="$t('settings.operations.contactsHint')"
        help="operations/operations-settings#contacts" :empty="$t('settings.operations.noContacts')" :add-label="$t('settings.operations.addContact')"
        :fields="contactFields" :items="settings.contacts" :saving="saving" @save="items => saveList('contacts', 'contacts', items)"
      />
      <SettingsOperationsDocuments v-show="shows('documents')" :documents="settings.documents" @changed="value => settings = value" />
      <div v-show="shows('ropePositions')" class="space-y-6">
        <SettingsOperationsList
          name="ropePositions" :title="$t('settings.operations.ropePositions')" :hint="$t('settings.operations.ropePositionsHint')"
          help="operations/operations-settings#ropes" :empty="$t('settings.operations.noPositions')" :add-label="$t('settings.operations.addPosition')"
          :fields="[{ key: 'name', label: $t('settings.operations.position'), max: 50 }]" :items="settings.ropePositions" unique :saving="saving"
          @save="items => saveList('rope-positions', 'positions', items)"
        />
        <SettingsOperationsRopeAssignment :settings="settings" @changed="value => settings = value" />
      </div>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { OperationsRoleSettings, OperationsSettings, OperationsSettingsSection } from '~/types/flight-operations'

/**
 * The operations settings ("Betriebseinstellungen", operations administrators): which services make a member a flight
 * director (runs the flight operations) or a flight instructor (approves checklists), like the service of the winch
 * drivers in the winch book settings; the operating directions and sectors the flight directors choose from, contacts
 * and emergency numbers, documents for the flight directors and where the ropes of the winch lie.
 */
const props = defineProps<{ section?: OperationsSettingsSection }>()
const shows = (section: OperationsSettingsSection) => !props.section || props.section === section

const { t } = useI18n()
const toast = useToast()
const userStore = useUserStore()

const roles = ref<OperationsRoleSettings | null>(null)
const settings = ref<OperationsSettings | null>(null)
const directorIds = ref<string[]>([])
const instructorIds = ref<string[]>([])
const saving = ref(false)
const errorMessage = ref<string | null>(null)

/** Digits, spaces and + ( ) / . - like the backend. */
const PHONE = /^[0-9+()/ .-]*$/
const contactFields = computed(() => [
  { key: 'name', label: t('settings.operations.contactName'), max: 100 },
  { key: 'kind', label: t('settings.operations.contactKind'), options: [
    { label: t('settings.operations.contactKinds.EMERGENCY'), value: 'EMERGENCY' },
    { label: t('settings.operations.contactKinds.CONTACT'), value: 'CONTACT' }
  ] },
  { key: 'phone', label: t('settings.operations.phone'), max: 50, type: 'tel', pattern: PHONE },
  { key: 'note', label: t('settings.operations.note'), max: 300, wide: true }
])

/** Replaces one of the lists; the answer is the whole settings. */
const saveList = async (path: string, field: string, items: Record<string, string | null>[]) => {
  saving.value = true
  const { data, error } = await useAPI<OperationsSettings>(`/operations/settings/${path}`, { method: 'PUT', body: { [field]: items } })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('settings.operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  settings.value = data.value as OperationsSettings
  toast.add({ title: t('settings.operations.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const serviceItems = computed(() => (roles.value?.services ?? []).map(service => ({ label: service.name, value: service.id })))

const showRoles = (value: OperationsRoleSettings) => {
  roles.value = value
  directorIds.value = value.flightDirectorServices.map(service => service.id)
  instructorIds.value = value.flightInstructorServices.map(service => service.id)
}

const saveRoles = async () => {
  saving.value = true
  const { data, error } = await useAPI<OperationsRoleSettings>('/operations/settings/roles', {
    method: 'PUT', body: { flightDirectorServiceIds: directorIds.value, flightInstructorServiceIds: instructorIds.value }
  })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('settings.operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  showRoles(data.value as OperationsRoleSettings)
  // the own roles may have changed with it
  await userStore.refreshOperationsAccess()
  toast.add({ title: t('settings.operations.rolesSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

onMounted(async () => {
  const [rolesAnswer, settingsAnswer] = await Promise.all([
    useAPI<OperationsRoleSettings>('/operations/settings/roles', { method: 'GET' }),
    useAPI<OperationsSettings>('/operations/settings', { method: 'GET' })
  ])
  if (rolesAnswer.error.value || settingsAnswer.error.value) {
    errorMessage.value = t('settings.operations.loadError')
    return
  }
  showRoles(rolesAnswer.data.value as OperationsRoleSettings)
  settings.value = settingsAnswer.data.value as OperationsSettings
})
</script>
